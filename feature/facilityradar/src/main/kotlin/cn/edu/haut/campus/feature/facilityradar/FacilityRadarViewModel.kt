package cn.edu.haut.campus.feature.facilityradar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.facility.FacilityCatalogEntry
import cn.edu.haut.campus.core.facility.FacilityDirectory
import cn.edu.haut.campus.core.facility.FacilityEffectiveState
import cn.edu.haut.campus.core.facility.FacilityIndoorAccess
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.core.facility.FacilityPlaceReport
import cn.edu.haut.campus.core.facility.FacilityPlaceStatus
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.facility.FacilityStatusSubscription
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerKind
import cn.edu.haut.campus.core.facility.FacilityTimerReminder
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMapTarget
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMetricStatusUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarDetailUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarItemUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiEffect
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiState
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarViewMode
import cn.edu.haut.campus.feature.facilityradar.state.FacilityReportUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityTimerDraft
import cn.edu.haut.campus.feature.facilityradar.state.FacilityTimerUi
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 设施雷达状态边界：只渲染用户上报聚合/未知；手动计时永远不冒充设备真实剩余时间。 */
class FacilityRadarViewModel(
    private val repositoryFactory: suspend () -> FacilityRadarRepository,
    private val clock: Clock = Clock.systemUTC(),
    private val enableExpiryProjection: Boolean = true,
) : ViewModel() {
    private val repositoryReady = CompletableDeferred<FacilityRadarRepository>()
    private val mutableState = MutableStateFlow(FacilityRadarUiState(status = FacilityRadarStatus.LOADING))
    val uiState = mutableState.asStateFlow()
    private val mutableEffects = MutableSharedFlow<FacilityRadarUiEffect>(extraBufferCapacity = 8)
    val effects = mutableEffects.asSharedFlow()

    private var refreshJob: Job? = null
    private var detailJob: Job? = null
    private var actionJob: Job? = null
    private var expiryProjectionJob: Job? = null
    private var catalog: List<FacilityCatalogEntry> = emptyList()
    private var statuses: Map<String, List<FacilityPlaceStatus>> = emptyMap()
    private var reports: Map<String, List<FacilityPlaceReport>> = emptyMap()
    private var subscriptions: List<FacilityStatusSubscription> = emptyList()
    private var unverifiablePlaceRefs: Set<String> = emptySet()
    private var indoorGraph: IndoorRouteGraph? = null
    private var cloudFresh = false
    private var subscriptionFresh = false
    private var reportsFresh = emptySet<String>()
    private var refreshRevision = 0L
    private var lastSuccess: Instant? = null
    private var favorites: Set<String> = emptySet()
    private data class ReportDraft(
        val placeRef: String, val metric: String, val state: String, val correction: String?, val note: String
    )

    private fun FacilityRadarUiState.reportDraft() = ReportDraft(
        selectedPlaceRef.orEmpty(), reportMetric, reportState, detail?.correctionTargetReportId, reportNote
    )

    private var pendingReport: Pair<ReportDraft, Instant>? = null
    private var subscribeOperationKey: String? = null
    private var subscribeOperationPlaceRef: String? = null
    private var timers: List<FacilityTimer> = emptyList()
    private var zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private var partialMessage: String? = null

    init {
        viewModelScope.launch {
            try {
                val repository = repositoryFactory()
                zone = repository.zone
                repositoryReady.complete(repository)
                refresh()
            } catch (error: CancellationException) {
                repositoryReady.completeExceptionally(error)
                throw error
            } catch (error: Throwable) {
                repositoryReady.completeExceptionally(error)
                mutableState.update {
                    it.copy(status = FacilityRadarStatus.ERROR_TERMINAL, working = false, errorMessage = "设施雷达装配失败：" + messageOf(error))
                }
            }
        }
    }

    fun dispatch(action: FacilityRadarUiAction) {
        when (action) {
            FacilityRadarUiAction.BackClicked -> emit(FacilityRadarUiEffect.NavigateBack)
            FacilityRadarUiAction.RetryClicked -> refresh()
            FacilityRadarUiAction.LoginRequested -> emit(FacilityRadarUiEffect.NavigateToCloudLogin)
            FacilityRadarUiAction.PermissionRequested -> mutableState.update {
                it.copy(notice = "设施状态权限由校园云按学校账号判定；请确认账号仍具备访问权限后重试")
            }
            is FacilityRadarUiAction.ViewModeSelected -> mutableState.update { it.copy(viewMode = action.mode) }
            is FacilityRadarUiAction.CampusSelected -> {
                mutableState.update { it.copy(selectedCampus = action.id, visibleLimit = 12) }
                publishFiltered(currentContentStatus())
            }
            FacilityRadarUiAction.VerifiedOnlyToggled -> {
                mutableState.update { it.copy(verifiedOnly = !it.verifiedOnly, visibleLimit = 12) }
                publishFiltered(currentContentStatus())
            }
            FacilityRadarUiAction.FavoritesOnlyToggled -> {
                mutableState.update { it.copy(favoritesOnly = !it.favoritesOnly, visibleLimit = 12) }
                publishFiltered(currentContentStatus())
            }
            FacilityRadarUiAction.ShowMore -> mutableState.update { it.copy(visibleLimit = it.visibleLimit + 12) }
            is FacilityRadarUiAction.IndoorRoomChanged -> {
                indoorGraph = null
                mutableState.update { it.copy(indoorRoom = action.room.trim().take(30), indoorAdvice = null) }
            }
            FacilityRadarUiAction.PlanIndoor -> runAction {
                val before = mutableState.value
                if (before.supportsIndoor && before.indoorRoom.isNotBlank()) {
                    val graph = repository().indoorGraph()
                    val after = mutableState.value
                    if (before.selectedPlaceRef == after.selectedPlaceRef && before.indoorRoom == after.indoorRoom) {
                        indoorGraph = graph
                        publishDetail(if (graph == null) "室内路线图不可用，请按现场标识通行" else null)
                    }
                }
            }
            is FacilityRadarUiAction.QueryChanged -> {
                mutableState.update { it.copy(query = action.value.take(80), errorMessage = null) }
                publishFiltered(currentContentStatus())
            }
            is FacilityRadarUiAction.TypeFilterSelected -> {
                mutableState.update { it.copy(selectedType = action.typeKey) }
                publishFiltered(currentContentStatus())
            }
            is FacilityRadarUiAction.CapabilityFilterSelected -> {
                mutableState.update { it.copy(selectedCapability = action.capability) }
                publishFiltered(currentContentStatus())
            }
            is FacilityRadarUiAction.FacilitySelected -> selectFacility(action.placeRef)
            is FacilityRadarUiAction.FavoriteToggled -> runAction { toggleFavorite(action.placeRef) }
            is FacilityRadarUiAction.ReportMetricSelected -> mutableState.update {
                if (it.detail?.correctionTargetReportId != null && it.reportMetric != action.metric) {
                    return@update it.copy(errorMessage = "纠错须保持原指标，请先取消纠错再切换")
                }
                val metric = FacilityStatusMetric.fromWire(action.metric)
                val validState = if (FacilityObservationState.fromWire(it.reportState).metric == metric) it.reportState else statesForMetric(metric).first().wireName
                it.copy(reportMetric = action.metric, reportState = validState, errorMessage = null)
            }
            is FacilityRadarUiAction.ReportStateSelected -> mutableState.update { it.copy(reportState = action.state, errorMessage = null) }
            is FacilityRadarUiAction.ReportNoteChanged -> mutableState.update { it.copy(reportNote = action.value.take(280), errorMessage = null) }
            FacilityRadarUiAction.SubmitReportClicked -> {
                val draft = mutableState.value.reportDraft()
                runAction { if (mutableState.value.reportDraft() == draft) submitReport(draft) }
            }
            is FacilityRadarUiAction.CorrectionStarted -> mutableState.update { state ->
                val report = state.selectedPlaceRef?.let { reports[it] }?.singleOrNull { it.reportId == action.reportId }
                if (report == null || !canCorrect(report)) {
                    state.copy(errorMessage = "原报告已失效或不属于当前地点，请刷新核对")
                } else state.copy(
                    detail = state.detail?.copy(correctionTargetReportId = action.reportId),
                    reportMetric = report.metric.wireName, reportState = report.state.wireName,
                    reportNote = "", notice = "将追加纠错，请选择新的状态，原上报仍会保留"
                )
            }
            FacilityRadarUiAction.CorrectionCleared -> mutableState.update {
                it.copy(detail = it.detail?.copy(correctionTargetReportId = null))
            }
            FacilityRadarUiAction.SubscribeClicked -> {
                val target = mutableState.value.selectedPlaceRef
                runAction { if (mutableState.value.selectedPlaceRef == target) subscribeSelected() }
            }
            FacilityRadarUiAction.UnsubscribeClicked -> {
                val selected = mutableState.value.detail?.subscriptionId ?: return
                runAction { unsubscribe(selected) }
            }
            is FacilityRadarUiAction.CancelMissingSubscription -> {
                if (mutableState.value.missingSubscriptions.any { it.first == action.subscriptionId }) {
                    runAction { unsubscribe(action.subscriptionId) }
                }
            }
            is FacilityRadarUiAction.FlagReportClicked -> runAction { flagReport(action.reportId) }
            FacilityRadarUiAction.StartTimerClicked -> openTimerEditor()
            is FacilityRadarUiAction.EditTimerClicked -> openTimerEditor(action.timerId)
            is FacilityRadarUiAction.TimerMinutesChanged -> mutableState.update {
                it.copy(timerDraft = it.timerDraft?.copy(minutes = action.value.take(3)))
            }
            FacilityRadarUiAction.SaveTimerClicked -> runAction { saveTimer() }
            FacilityRadarUiAction.DismissTimerEditor -> mutableState.update { it.copy(timerDraft = null) }
            FacilityRadarUiAction.TimerNotificationSettings -> emit(FacilityRadarUiEffect.OpenTimerNotificationSettings)
            FacilityRadarUiAction.TimersResumed -> {
                val state = mutableState.value
                if (!state.working && state.status != FacilityRadarStatus.LOADING) {
                    if (subscriptions.isNotEmpty() || state.status == FacilityRadarStatus.OFFLINE) refresh()
                    else runAction { refreshTimers() }
                }
            }
            is FacilityRadarUiAction.TimerCompleted -> runAction { finishTimer(action.timerId, FacilityTimerStatus.COMPLETED) }
            is FacilityRadarUiAction.TimerCancelled -> runAction { finishTimer(action.timerId, FacilityTimerStatus.CANCELLED) }
        }
    }

    private fun refresh(completionNotice: String? = null) {
        refreshJob?.cancel()
        detailJob?.cancel()
        val revision = ++refreshRevision
        cloudFresh = false
        subscriptionFresh = false
        reportsFresh = emptySet()
        subscriptions = emptyList()
        reports = emptyMap()
        refreshJob = viewModelScope.launch {
            mutableState.update {
                it.copy(status = FacilityRadarStatus.LOADING, working = true, errorMessage = null, notice = null,
                    writesEnabled = false, subscriptionFresh = false, missingSubscriptions = emptyList())
            }
            partialMessage = null
            try {
                val repository = repository()
                val rows = repository.catalogEntries()
                if (revision != refreshRevision) return@launch
                val previous = catalog.associateBy { it.placeRef }
                val retained = rows.filter { previous[it.placeRef] == it }.mapTo(mutableSetOf()) { it.placeRef }
                catalog = rows
                statuses = statuses.filterKeys { it in retained }
                unverifiablePlaceRefs = rows.mapTo(mutableSetOf()) { it.placeRef }
                favorites = runCatching { repository.favorites() }.getOrElse {
                    partialMessage = "收藏读取失败：" + messageOf(it)
                    emptySet()
                }
                runCatching { applyTimerSnapshot(repository.syncTimers()) }.getOrElse {
                    if (it is CancellationException) throw it
                    partialMessage = appendPartial(partialMessage, "计时读取失败：" + messageOf(it))
                    timers = emptyList()
                }
                scheduleExpiryProjection()
                if (catalog.isEmpty()) {
                    val result = repository.listSubscriptions()
                    if (revision != refreshRevision) return@launch
                    if (result is CommunityResult.Success && result.staleness == Staleness.FRESH) {
                        subscriptionFresh = true
                        subscriptions = result.value.filter { it.schoolId == repository.scope.schoolId.value && it.active }
                    }
                    publishFiltered(FacilityRadarStatus.UNSUPPORTED, error = "当前学校暂无可用的地点目录")
                    return@launch
                }
                val statusResult = repository.queryStatuses(catalog.map { it.placeRef })
                if (revision != refreshRevision) return@launch
                when (statusResult) {
                    is CommunityResult.Success -> {
                        if (revision != refreshRevision) return@launch
                        val rowsById = catalog.associateBy { it.placeRef }
                        cloudFresh = statusResult.staleness == Staleness.FRESH
                        if (cloudFresh) lastSuccess = clock.instant()
                        statuses = statusResult.value.statuses.filter {
                            it.placeRef !in statusResult.value.unverifiablePlaceRefs &&
                                it.schoolId == repository.scope.schoolId.value &&
                                rowsById[it.placeRef]?.matches(it.schoolId, it.campusId, it.placeType) == true
                        }.groupBy { it.placeRef }
                        unverifiablePlaceRefs = rowsById.keys - statuses.keys
                        val subResult = repository.listSubscriptions()
                        if (revision != refreshRevision) return@launch
                        if (subResult is CommunityResult.Success) {
                            subscriptionFresh = subResult.staleness == Staleness.FRESH
                            subscriptions = subResult.value.filter {
                                it.schoolId == repository.scope.schoolId.value && it.active && it.cancelledAt == null
                            }
                        } else {
                            partialMessage = appendPartial(partialMessage, "订阅状态不可用：" + resultMessage(subResult))
                        }
                        val recovery = recoveryNotice(repository)
                        if (revision != refreshRevision) return@launch
                        val base = when {
                            !cloudFresh -> FacilityRadarStatus.STALE
                            partialMessage != null || !subscriptionFresh -> FacilityRadarStatus.PARTIAL
                            else -> FacilityRadarStatus.CONTENT
                        }
                        val cached = if (!cloudFresh) {
                            val time = statusResult.cachedAtEpochMillis?.let { timeFmt(Instant.ofEpochMilli(it)) }
                            "状态来自缓存" + (time?.let { "（$it）" } ?: "") + "，请联网核对后再上报或订阅"
                        } else null
                        val message = listOfNotNull(completionNotice, recovery, cached).joinToString("。").ifBlank { null }
                        publishFiltered(base, notice = message, error = partialMessage)
                        scheduleExpiryProjection()
                        mutableState.value.selectedPlaceRef?.let { loadReports(it, silent = true) }
                    }
                    else -> applyCloudFailure(statusResult)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableState.update {
                    it.copy(status = FacilityRadarStatus.ERROR_RETRYABLE, working = false, errorMessage = "设施雷达加载失败：" + messageOf(error))
                }
            }
        }
    }

    private suspend fun recoveryNotice(repository: FacilityRadarRepository): String? {
        if (!cloudFresh || !subscriptionFresh) return null
        return try {
            val places = repository.recoveredPlaces(statuses.values.flatten(), clock.instant())
            val names = catalog.filter { it.placeRef in places }.map { it.name }
            if (names.isEmpty()) null else "订阅的设施有新的可用上报：" + names.joinToString("、") + "。请现场核实"
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            partialMessage = appendPartial(partialMessage, "恢复提醒暂时无法核对")
            null
        }
    }

    private fun applyCloudFailure(result: CommunityResult<*>) {
        val status = when (result) {
            is CommunityResult.Disabled -> FacilityRadarStatus.UNSUPPORTED
            CommunityResult.AuthenticationRequired -> FacilityRadarStatus.NEEDS_LOGIN
            CommunityResult.NotEnabled -> FacilityRadarStatus.UNSUPPORTED
            is CommunityResult.Failure -> when {
                result.error.kind == CommunityErrorKind.NETWORK -> FacilityRadarStatus.OFFLINE
                result.error.statusCode == 403 -> FacilityRadarStatus.NEEDS_PERMISSION
                result.error.kind == CommunityErrorKind.CONTRACT -> FacilityRadarStatus.ERROR_TERMINAL
                result.error.retryable -> FacilityRadarStatus.ERROR_RETRYABLE
                else -> FacilityRadarStatus.ERROR_TERMINAL
            }
            is CommunityResult.Success -> FacilityRadarStatus.CONTENT
        }
        if (status == FacilityRadarStatus.OFFLINE) {
            unverifiablePlaceRefs = unverifiablePlaceRefs - statuses.keys
        } else {
            statuses = emptyMap()
            lastSuccess = null
        }
        val hint = if (status == FacilityRadarStatus.OFFLINE && statuses.isNotEmpty()) {
            lastSuccess?.let { "上次联网核对于 " + timeFmt(it) + "，仅供参考，到期后显示未知" }
        } else null
        publishFiltered(status, error = resultMessage(result), notice = hint)
        scheduleExpiryProjection()
    }

    private fun scheduleExpiryProjection() {
        expiryProjectionJob?.cancel()
        if (!enableExpiryProjection) return
        val next = nextExpiryEpochMs() ?: return
        val delayMs = (next - clock.millis()).coerceAtLeast(1L)
        expiryProjectionJob = viewModelScope.launch {
            delay(delayMs)
            publishFiltered(currentContentStatus())
            scheduleExpiryProjection()
        }
    }

    private fun nextExpiryEpochMs(): Long? {
        val now = clock.millis()
        val nextStatus = statuses.values.flatten().flatMap { status ->
            if (status.effectiveState == FacilityEffectiveState.CONTESTED) {
                status.divergentStates.map { it.expiresAt(status.metric).toEpochMilli() } +
                    listOfNotNull(status.expiresAt?.toEpochMilli())
            } else {
                listOfNotNull(status.expiresAt?.toEpochMilli())
            }
        }.filter { it > now }.minOrNull()
        val nextTimer = timers.filter { it.status == FacilityTimerStatus.ACTIVE && it.dueAtEpochMs > now }
            .minOfOrNull { it.dueAtEpochMs }
        val nextReport = reports.values.flatten().map {
            minOf(it.expiresAt, it.observedAt.plusSeconds(it.metric.ttlSeconds.toLong())).toEpochMilli()
        }.filter { it > now }.minOrNull()
        return listOfNotNull(nextStatus, nextTimer, nextReport).minOrNull()
    }

    private fun selectFacility(placeRef: String) {
        if (catalog.none { it.placeRef == placeRef }) return
        if (placeRef != mutableState.value.selectedPlaceRef) indoorGraph = null
        mutableState.update {
            it.copy(selectedPlaceRef = placeRef, detail = null, errorMessage = null, reportNote = "", indoorRoom = "", indoorAdvice = null)
        }
        publishDetail()
        loadReports(placeRef, silent = false)
    }

    private fun loadReports(placeRef: String, silent: Boolean) {
        detailJob?.cancel()
        val revision = refreshRevision
        detailJob = viewModelScope.launch {
            try {
                val repo = repository()
                val entry = catalog.singleOrNull { it.placeRef == placeRef } ?: return@launch
                if (!silent && !canWrite(placeRef)) {
                    if (!cloudFresh || !entry.canQuery(repo.scope.schoolId.value)) return@launch
                    // 区域查询不返回零上报地点。用户选择后只核实该地点。
                    val exact = repo.queryStatuses(listOf(placeRef))
                    if (revision != refreshRevision || mutableState.value.selectedPlaceRef != placeRef) return@launch
                    if (exact !is CommunityResult.Success || exact.staleness != Staleness.FRESH ||
                        placeRef in exact.value.unverifiablePlaceRefs) return@launch
                    val verified = exact.value.statuses.filter {
                        it.placeRef == placeRef && entry.matches(it.schoolId, it.campusId, it.placeType)
                    }
                    if (verified.isEmpty()) return@launch
                    statuses = statuses + (placeRef to verified)
                    unverifiablePlaceRefs = unverifiablePlaceRefs - placeRef
                    publishDetail()
                    scheduleExpiryProjection()
                }
                if (!canWrite(placeRef)) return@launch
                val result = repo.listReports(placeRef)
                if (revision != refreshRevision || mutableState.value.selectedPlaceRef != placeRef) return@launch
                when (result) {
                    is CommunityResult.Success -> {
                        reportsFresh = if (result.staleness == Staleness.FRESH) reportsFresh + placeRef else reportsFresh - placeRef
                        reports = reports + (placeRef to result.value.filter {
                            it.placeRef == placeRef && entry.matches(it.schoolId, it.campusId, it.placeType)
                        }.sortedByDescending { it.reportedAt })
                        publishDetail()
                        scheduleExpiryProjection()
                    }
                    else -> if (!silent) {
                        partialMessage = appendPartial(partialMessage, "上报历史不可用：" + resultMessage(result))
                        publishFiltered(FacilityRadarStatus.PARTIAL, error = partialMessage)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (!silent) publishFiltered(FacilityRadarStatus.PARTIAL, error = "上报历史读取失败：" + messageOf(error))
            }
        }
    }

    private suspend fun toggleFavorite(placeRef: String) {
        val updated = if (placeRef in favorites) favorites - placeRef else favorites + placeRef
        repository().writeFavorites(updated)
        favorites = updated
        publishFiltered(currentContentStatus(), notice = if (placeRef in favorites) "已收藏设施" else "已取消收藏")
    }

    private fun canWrite(ref: String): Boolean =
        cloudFresh && ref !in unverifiablePlaceRefs && !statuses[ref].isNullOrEmpty() &&
            catalog.any { it.placeRef == ref && it.catalogWarning == null }

    private fun canCorrect(report: FacilityPlaceReport) =
        canWrite(report.placeRef) && report.placeRef in reportsFresh && report.aggregationEligible &&
            report.correctedByReportIds.isEmpty() && !report.isExpiredAt(clock.instant())

    private suspend fun submitReport(draft: ReportDraft) {
        val selected = mutableState.value.selectedEntry ?: throw IllegalStateException("请先选择设施")
        val metric = FacilityStatusMetric.fromWire(mutableState.value.reportMetric)
        val state = FacilityObservationState.fromWire(mutableState.value.reportState)
        require(state.metric == metric) { "状态与指标不匹配" }
        check(canWrite(selected.placeRef)) { "请先在线核实地点和目录版本" }
        val correction = mutableState.value.detail?.correctionTargetReportId
        if (correction != null) {
            val original = reports[selected.placeRef].orEmpty().singleOrNull { it.reportId == correction }
            check(original != null && original.metric == metric && canCorrect(original)) {
                "原报告已过期或指标不匹配，请重新核对"
            }
        }
        // 同一未确认操作重试必须沿用原观测时间，否则服务端会收到另一条幂等键。
        val observedAt = pendingReport?.takeIf { it.first == draft }?.second ?: clock.instant()
        if (!observedAt.plusSeconds(metric.ttlSeconds.toLong()).isAfter(clock.instant())) {
            pendingReport = null
            error("上次观测已经过期，请核对现场情况后重新提交")
        }
        pendingReport = draft to observedAt
        when (val result = repository().submitReport(
            placeRef = selected.placeRef,
            metric = metric,
            state = state,
            observedAt = observedAt,
            correctsReportId = correction,
            note = mutableState.value.reportNote,
        )) {
            is CommunityResult.Success -> {
                pendingReport = null
                if (mutableState.value.reportDraft() == draft) mutableState.update {
                    it.copy(reportNote = "", detail = it.detail?.copy(correctionTargetReportId = null))
                }
                refresh(completionNotice = if (correction == null) "状态上报已提交" else "纠错已追加；原上报仍保留")
            }
            else -> mutableState.update { it.copy(errorMessage = resultMessage(result)) }
        }
    }

    private suspend fun subscribeSelected() {
        val selected = mutableState.value.selectedEntry ?: throw IllegalStateException("请先选择设施")
        check(subscriptionFresh && canWrite(selected.placeRef)) { "请先在线核实地点和订阅状态" }
        if (selected.subscribed) return
        val key = subscribeOperationKey.takeIf { subscribeOperationPlaceRef == selected.placeRef }
            ?: ("fr-sub-" + UUID.randomUUID().toString()).also {
                subscribeOperationKey = it
                subscribeOperationPlaceRef = selected.placeRef
            }
        when (val result = repository().subscribe(selected.placeRef, FacilityStatusMetric.entries.toSet(), key)) {
            is CommunityResult.Success -> {
                subscriptions = (subscriptions.filterNot { it.subscriptionId == result.value.subscriptionId } + result.value).distinctBy { it.subscriptionId }
                subscribeOperationKey = null
                subscribeOperationPlaceRef = null
                val recovery = recoveryNotice(repository())
                publishDetail(notice = recovery ?: "已订阅该地点，刷新时会核对设备恢复情况")
            }
            else -> mutableState.update { it.copy(errorMessage = resultMessage(result)) }
        }
    }

    private suspend fun unsubscribe(subscriptionId: String) {
        check(subscriptionFresh && subscriptions.any { it.subscriptionId == subscriptionId }) {
            "请联网确认订阅后再取消"
        }
        when (val result = repository().unsubscribe(subscriptionId)) {
            is CommunityResult.Success -> {
                subscriptions = subscriptions.filterNot { it.subscriptionId == subscriptionId }
                subscribeOperationKey = null
                subscribeOperationPlaceRef = null
                publishDetail(notice = "已取消订阅")
            }
            else -> mutableState.update { it.copy(errorMessage = resultMessage(result)) }
        }
    }

    private suspend fun flagReport(reportId: String) {
        val place = mutableState.value.selectedPlaceRef ?: return
        check(canWrite(place) && place in reportsFresh &&
            reports[place].orEmpty().any { it.reportId == reportId && !it.isOwnReport }) { "请先核实报告所属地点" }
        when (val result = repository().flagReport(reportId, "INCORRECT", "用户在设施雷达中标记为不准确")) {
            is CommunityResult.Success -> mutableState.update { it.copy(notice = "举报已提交，审核前原上报仍按既有规则展示") }
            else -> mutableState.update { it.copy(errorMessage = resultMessage(result)) }
        }
    }

    private fun openTimerEditor(timerId: String? = null) {
        val draft = if (timerId != null) {
            val timer = timers.firstOrNull { it.timerId == timerId && it.status == FacilityTimerStatus.ACTIVE } ?: return
            FacilityTimerDraft(timer.timerId, timer.placeRef, timer.facilityName, timer.kind, timer.durationMinutes.toString())
        } else {
            val selected = mutableState.value.selectedEntry ?: return
            val kind = when (selected.typeLabel) {
                "洗衣机" -> FacilityTimerKind.WASHING
                "烘干机" -> FacilityTimerKind.DRYING
                "自行车充电点" -> FacilityTimerKind.CHARGING
                else -> FacilityTimerKind.CUSTOM
            }
            FacilityTimerDraft(null, selected.placeRef, selected.name, kind, kind.defaultMinutes.toString())
        }
        mutableState.update { it.copy(timerDraft = draft) }
    }

    private suspend fun saveTimer() {
        val draft = mutableState.value.timerDraft ?: return
        val duration = draft.duration ?: return
        val now = clock.millis()
        val timer = FacilityTimer(
            timerId = draft.timerId ?: UUID.randomUUID().toString(),
            placeRef = draft.placeRef,
            facilityName = draft.facilityName,
            kind = draft.kind,
            durationMinutes = duration,
            startedAtEpochMs = now,
            dueAtEpochMs = now + duration * 60_000L,
            status = FacilityTimerStatus.ACTIVE,
            reminder = FacilityTimerReminder.PENDING,
        )
        val snapshot = repository().syncTimers { previous ->
            check(draft.timerId == null || previous.any { it.timerId == draft.timerId && it.status == FacilityTimerStatus.ACTIVE }) {
                "计时已结束，请重新设置"
            }
            val other = previous.filterNot { it.timerId == timer.timerId }
            val active = other.filter { it.status == FacilityTimerStatus.ACTIVE } + timer
            check(active.size <= 100) { "请先结束一个计时，再新建计时" }
            other.filter { it.status != FacilityTimerStatus.ACTIVE }.takeLast(100 - active.size) + active
        }
        applyTimerSnapshot(snapshot)
        mutableState.update { it.copy(timerDraft = null) }
        publishFiltered(currentContentStatus(), notice = if (draft.timerId == null) "已设置手动计时" else "计时已从现在重新开始")
        scheduleExpiryProjection()
    }

    private suspend fun finishTimer(timerId: String, status: FacilityTimerStatus) {
        val now = clock.millis()
        applyTimerSnapshot(repository().syncTimers { previous ->
            previous.map { timer ->
                if (timer.timerId != timerId || timer.status != FacilityTimerStatus.ACTIVE) timer else timer.copy(
                    status = status,
                    completedAtEpochMs = if (status == FacilityTimerStatus.COMPLETED) now else null,
                    cancelledAtEpochMs = if (status == FacilityTimerStatus.CANCELLED) now else null,
                    reminder = FacilityTimerReminder.NONE,
                )
            }
        })
        publishFiltered(currentContentStatus(), notice = if (status == FacilityTimerStatus.COMPLETED) "计时已完成" else "计时已取消")
        scheduleExpiryProjection()
    }

    private suspend fun refreshTimers() {
        applyTimerSnapshot(repository().syncTimers())
        publishFiltered(currentContentStatus())
        scheduleExpiryProjection()
    }

    private fun applyTimerSnapshot(snapshot: FacilityTimerSnapshot) {
        timers = snapshot.timers
        mutableState.update { it.copy(reminderAvailability = snapshot.reminderAvailability) }
    }

    private fun publishDetail(notice: String? = null) {
        publishFiltered(currentContentStatus(), notice = notice)
    }

    private fun publishFiltered(
        status: FacilityRadarStatus,
        error: String? = null,
        notice: String? = null,
    ) {
        val now = clock.instant()
        val state = mutableState.value
        val filtered = catalog.filter { entry ->
            val query = state.query.trim()
            val queryMatches = query.isEmpty() || entry.name.contains(query, true) ||
                entry.locationLabel.contains(query, true) || entry.typeLabel.contains(query, true) ||
                entry.capabilities.any { FacilityCatalogProjectorDisplay.label(it).contains(query, true) }
            val typeMatches = state.selectedType == null || entry.typeKey == state.selectedType
            val capabilityMatches = state.selectedCapability == null || state.selectedCapability in entry.capabilities
            queryMatches && typeMatches && capabilityMatches &&
                (!state.verifiedOnly || (canWrite(entry.placeRef) && subscriptionFresh)) &&
                (!state.favoritesOnly || entry.placeRef in favorites) &&
                (state.selectedCampus == null || entry.campusId == state.selectedCampus)
        }
        val points = filtered.mapNotNull { it.location }.takeIf { it.isNotEmpty() }
        val minLat = points?.minOf { it.latitude } ?: 0.0
        val maxLat = points?.maxOf { it.latitude } ?: 1.0
        val minLng = points?.minOf { it.longitude } ?: 0.0
        val maxLng = points?.maxOf { it.longitude } ?: 1.0
        val items = filtered.map { entry ->
            val subscription = subscriptions.firstOrNull { it.placeRef == entry.placeRef && it.active }
            val itemStatuses = statuses[entry.placeRef].orEmpty().map { metricStatusUi(it.projectedAt(now)) }
            val timer = timers.firstOrNull { it.placeRef == entry.placeRef && it.status == FacilityTimerStatus.ACTIVE }
            val x = entry.location?.let { if (maxLng == minLng) 0.5f else ((it.longitude - minLng) / (maxLng - minLng)).toFloat().coerceIn(0.04f, 0.96f) }
            val y = entry.location?.let { if (maxLat == minLat) 0.5f else (1.0 - (it.latitude - minLat) / (maxLat - minLat)).toFloat().coerceIn(0.04f, 0.96f) }
            entry.toUi(itemStatuses, entry.placeRef in favorites, subscription != null, timer, x, y, entry.placeRef in unverifiablePlaceRefs)
        }
        val effectiveStatus = if (status == FacilityRadarStatus.CONTENT && items.isEmpty()) FacilityRadarStatus.EMPTY else status
        val selectedRef = state.selectedPlaceRef?.takeIf { ref -> items.any { it.placeRef == ref } } ?: items.firstOrNull()?.placeRef
        val supportsIndoor = catalog.any {
            it.placeRef == selectedRef && it.buildingRef == FacilityIndoorAccess.PILOT_BUILDING
        }
        if (!supportsIndoor || selectedRef != state.selectedPlaceRef) indoorGraph = null
        val advice = indoorGraph?.let { graph ->
            val directory = FacilityDirectory(catalog.first().provenance.provenance.schoolId, catalog)
            val route = FacilityIndoorAccess.plan(graph, directory, state.indoorRoom, statuses.values.flatten(), now, zone)
            if (route == null) "未匹配唯一门牌、图已过期或入口不可通行，请核对现场标识"
            else {
                val prefix = if (cloudFresh) "按已知通行报告估算，室内图未经实地核验" else "离线参考，无法核对最新封路"
                prefix + "。从" + route.startNode.title + "至" + route.endNode.title +
                    "，室内约 " + route.totalDistanceMeters.toInt() + " 米。入口开放情况请现场核实。"
            }
        }
        val detail = selectedRef?.let { ref ->
            val subscription = subscriptions.firstOrNull { it.placeRef == ref && it.active }
            FacilityRadarDetailUi(
                placeRef = ref,
                subscriptionId = subscription?.subscriptionId,
                subscriptionLabel = when {
                    !subscriptionFresh -> "订阅状态待联网确认"
                    subscription == null -> "未订阅"
                    else -> "已订阅 " + subscription.metrics.size + " 类状态"
                },
                reports = reports[ref].orEmpty().map(::reportUi),
                correctionTargetReportId = state.detail?.takeIf { it.placeRef == ref }?.correctionTargetReportId,
            )
        }
        mutableState.update {
            it.copy(
                status = effectiveStatus,
                entries = items,
                campuses = catalog.map { row -> row.campusId to (row.campusName ?: row.campusId) }.distinctBy { pair -> pair.first },
                supportsIndoor = supportsIndoor,
                indoorAdvice = advice,
                selectedPlaceRef = selectedRef,
                detail = detail,
                reportNote = if (state.selectedPlaceRef == selectedRef) it.reportNote else "",
                subscriptionFresh = subscriptionFresh,
                missingSubscriptions = subscriptions.mapNotNull { sub ->
                    val ref = sub.placeRef ?: return@mapNotNull null
                    if (catalog.any { row -> row.placeRef == ref }) null else sub.subscriptionId to ref
                },
                writesEnabled = selectedRef?.let(::canWrite) == true,
                availableTypes = catalog.map { entry -> entry.typeKey to entry.typeLabel }.distinct().sortedBy { pair -> pair.second },
                availableCapabilities = catalog.flatMap { entry -> entry.capabilities }.distinct().sorted().map { key -> key to FacilityCatalogProjectorDisplay.label(key) },
                timers = timers.filter { timer -> timer.status == FacilityTimerStatus.ACTIVE }.map(::timerUi),
                working = actionJob?.isActive == true,
                errorMessage = error,
                notice = notice ?: it.notice.takeIf { existing -> error == null },
            )
        }
    }

    private fun metricStatusUi(status: FacilityPlaceStatus): FacilityMetricStatusUi {
        val divergence = if (status.effectiveState == FacilityEffectiveState.CONTESTED) {
            status.divergentStates.joinToString("；") { it.state.label + "（云端快照计数 " + it.reportCount + " 条/" + it.reporterCount + " 人，非当前精确值）" }
        } else null
        return FacilityMetricStatusUi(
            metric = status.metric.wireName,
            metricLabel = status.metric.label,
            stateLabel = status.effectiveState.label,
            freshnessLabel = when (status.provenanceFreshness) {
                cn.edu.haut.campus.core.facility.FacilityStatusFreshness.FRESH -> "TTL 内"
                cn.edu.haut.campus.core.facility.FacilityStatusFreshness.STALE -> "可能陈旧"
                cn.edu.haut.campus.core.facility.FacilityStatusFreshness.UNKNOWN -> "未知"
            },
            reportCountLabel = "云端快照计数 " + status.activeReportCount + " 条 / " + status.reporterCount + " 人（非当前精确值）",
            expiryLabel = status.expiresAt?.let { "有效至 " + timeFmt(it) } ?: "无未过期上报",
            divergenceLabel = divergence,
            unknownReasonLabel = status.unknownReason?.label,
            provenanceLabel = status.provenanceKind.label + " · 非官方实时" +
                (status.latestReportedAt?.let { " · 最近上报 " + timeFmt(it) } ?: ""),
            contested = status.effectiveState == FacilityEffectiveState.CONTESTED,
            unknown = status.effectiveState == FacilityEffectiveState.UNKNOWN,
        )
    }

    private fun FacilityCatalogEntry.toUi(
        metricStatuses: List<FacilityMetricStatusUi>,
        favorite: Boolean,
        subscribed: Boolean,
        timer: FacilityTimer?,
        x: Float?,
        y: Float?,
        cloudUnverifiable: Boolean,
    ): FacilityRadarItemUi {
        val avoided = statuses[placeRef].orEmpty().filter { FacilityIndoorAccess.avoid(it, clock.instant()) }
        val primary = metricStatuses.minWithOrNull(compareBy<FacilityMetricStatusUi>(
            { ui -> avoided.none { it.metric.wireName == ui.metric } },
            { it.unknown }, { !it.contested }, { metricOrder(it.metric) }
        ))
        return FacilityRadarItemUi(
            placeRef = placeRef,
            name = name,
            typeLabel = typeLabel,
            locationLabel = locationLabel,
            capabilityLabels = capabilities.sorted().map(FacilityCatalogProjectorDisplay::label),
            openingHours = openingHours,
            priceLabel = priceLabel,
            paymentLabel = paymentLabel,
            instructions = instructions,
            provenanceLabel = listOfNotNull(
                catalogVersion?.let { "目录版本 $it" } ?: "本地地点目录", catalogWarning, "未经官方实时核验"
            ).joinToString(" · "),
            favorite = favorite,
            subscribed = subscribed,
            statuses = metricStatuses,
            primaryStatusLabel = when {
                catalogWarning != null -> catalogWarning ?: "目录需核对"
                cloudUnverifiable -> "状态不可核验：云端未返回/未登记"
                avoided.isNotEmpty() && primary != null -> "建议绕行 · " + primary.metricLabel + "：" + primary.stateLabel
                primary != null -> primary.metricLabel + "：" + primary.stateLabel
                else -> "未知：无近期上报"
            },
            primaryContested = !cloudUnverifiable && primary?.contested == true,
            primaryUnknown = cloudUnverifiable || primary?.unknown != false,
            cloudUnverifiable = cloudUnverifiable,
            activeTimer = timer?.let(::timerUi),
            mapX = x,
            mapY = y,
            mapTarget = buildingRef?.takeIf { catalogWarning == null }?.let { building ->
                FacilityMapTarget(provenance.provenance.schoolId.value, campusId, placeRef, building, buildingName ?: name)
            },
        )
    }

    private fun reportUi(report: FacilityPlaceReport): FacilityReportUi = FacilityReportUi(
        reportId = report.reportId,
        stateLabel = report.metric.label + "：" + report.state.label,
        timeLabel = "观测 " + timeFmt(report.observedAt) + " · 上报 " + timeFmt(report.reportedAt) +
            if (report.isExpiredAt(clock.instant())) " · 已过期，仅供回看" else " · 有效至 " + timeFmt(report.expiresAt),
        kindLabel = if (report.reportKind == cn.edu.haut.campus.core.facility.FacilityReportKind.CORRECTION) "追加纠错" else "观测上报",
        moderationLabel = report.moderationState.label,
        reporterLabel = if (report.isOwnReport) "我（" + report.reporterAlias + "）" else report.reporterAlias,
        correctionLabel = report.correctsReportId?.let { "纠正 " + it.take(8) } ?: report.correctedByReportIds.size.takeIf { it > 0 }?.let { "被 $it 条纠错引用" },
        note = report.note,
        canCorrect = canCorrect(report),
        canFlag = !report.isOwnReport && report.placeRef in reportsFresh && canWrite(report.placeRef),
    )

    private fun timerUi(timer: FacilityTimer): FacilityTimerUi = FacilityTimerUi(
        timerId = timer.timerId,
        label = timer.facilityName + " · " + timer.kind.label + "（手动计时）",
        dueLabel = timeFmt(Instant.ofEpochMilli(timer.dueAtEpochMs)) + if (timer.isDue(clock.millis())) " 已到时" else " 到时",
        active = timer.status == FacilityTimerStatus.ACTIVE,
    )

    private suspend fun repository(): FacilityRadarRepository = repositoryReady.await()
    private fun currentContentStatus(): FacilityRadarStatus = when {
        mutableState.value.status in setOf(FacilityRadarStatus.NEEDS_LOGIN, FacilityRadarStatus.NEEDS_PERMISSION, FacilityRadarStatus.OFFLINE, FacilityRadarStatus.UNSUPPORTED, FacilityRadarStatus.ERROR_TERMINAL, FacilityRadarStatus.ERROR_RETRYABLE) -> mutableState.value.status
        mutableState.value.status == FacilityRadarStatus.STALE -> FacilityRadarStatus.STALE
        partialMessage != null || !subscriptionFresh -> FacilityRadarStatus.PARTIAL
        else -> FacilityRadarStatus.CONTENT
    }
    private fun emit(effect: FacilityRadarUiEffect) { viewModelScope.launch { mutableEffects.emit(effect) } }
    private fun runAction(block: suspend () -> Unit) {
        if (actionJob?.isActive == true) return
        actionJob = viewModelScope.launch {
            mutableState.update { it.copy(working = true, errorMessage = null) }
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableState.update { it.copy(errorMessage = error.message ?: error::class.simpleName) }
            } finally {
                mutableState.update { it.copy(working = false) }
            }
        }
    }
    private fun timeFmt(instant: Instant): String = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(zone).format(instant)
    private fun metricOrder(metric: String): Int = when (metric) {
        "SAFETY" -> 0; "OPERATION" -> 1; "ACCESS" -> 2; else -> 3
    }
    private fun appendPartial(old: String?, add: String): String = listOfNotNull(old, add).distinct().joinToString("；")
    private fun messageOf(error: Throwable): String = error.message ?: error::class.simpleName.orEmpty()
    private fun resultMessage(result: CommunityResult<*>): String = when (result) {
        is CommunityResult.Failure -> result.error.message
        is CommunityResult.Disabled -> result.reason
        CommunityResult.AuthenticationRequired -> "需要登录校园云账号"
        CommunityResult.NotEnabled -> "设施状态能力未开启"
        is CommunityResult.Success -> "成功"
    }

    companion object {
        fun statesForMetric(metric: FacilityStatusMetric): List<FacilityObservationState> =
            FacilityObservationState.entries.filter { it.metric == metric }

        fun factory(
            repositoryFactory: suspend () -> FacilityRadarRepository,
            clock: Clock,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(FacilityRadarViewModel::class.java))
                    @Suppress("UNCHECKED_CAST")
                    return FacilityRadarViewModel(repositoryFactory, clock) as T
                }
            }
    }
}

private object FacilityCatalogProjectorDisplay {
    fun label(key: String): String = cn.edu.haut.campus.core.facility.FacilityCatalogProjector.capabilityLabel(key)
}
