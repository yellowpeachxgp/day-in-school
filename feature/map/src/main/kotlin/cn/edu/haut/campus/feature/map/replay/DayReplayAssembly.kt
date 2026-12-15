package cn.edu.haut.campus.feature.map.replay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.guide.android.GuideAndroidRuntimeRegistry
import cn.edu.haut.campus.core.timeline.TimelineEvent
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive

/** 回放可选播放速度（每分钟游标推进的分钟数/真实秒）。 */
internal val DAY_REPLAY_SPEEDS = listOf(5f, 15f, 60f)

private class DayReplayEventsEnvelope(val events: List<TimelineEvent>)

/**
 * 一日回放 Compose 状态装配：收集 Timeline/楼宇/考试 Flow，按选中日期投影回放计划，
 * 驱动播放游标；不渲染 UI、不触碰平台 API。
 */
@Composable
internal fun rememberDayReplayAssembly(
    repository: CampusRepository,
    comparisonOnly: Boolean
): DayReplayAssembly {
    val scope = rememberCoroutineScope()
    val zone = remember(repository) { repository.timeZone }
    val today = remember(zone) { LocalDate.now(zone) }

    val context = LocalContext.current.applicationContext
    val projection = remember(repository, context) {
        val guide = if (repository.supportsHautServices) {
            GuideAndroidRuntimeRegistry.hautGuide(context, repository.currentAccountDatabase, zone).timelineSource
        } else null
        dayReplayEventsProjection(repository, scope, guide)
    }
    val eventsFlow = remember(projection) {
        projection.observeEvents().map<List<TimelineEvent>, DayReplayEventsEnvelope?> { DayReplayEventsEnvelope(it) }
    }
    val eventsEnvelope by eventsFlow.collectAsState(initial = null)
    val buildings by repository.timetableRepository.buildingsFlow.collectAsState(initial = emptyList())
    val aliases by repository.timetableRepository.buildingAliasesFlow.collectAsState(initial = emptyList())
    val exams by repository.examRepository.examSchedulesFlow.collectAsState(initial = emptyList())

    var primaryDate by remember { mutableStateOf(today) }
    var alternateEnabled by remember(comparisonOnly) { mutableStateOf(comparisonOnly) }
    var alternateDate by remember { mutableStateOf(today.plusDays(7)) }
    var playing by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableStateOf(1) }
    var cursorMinute by remember { mutableFloatStateOf(8f * 60f) }

    val loading = eventsEnvelope == null
    val events = eventsEnvelope?.events.orEmpty()
    val buildingsById = remember(buildings) { buildings.associateBy { it.id } }
    val examRooms = remember(exams) { examRoomLookup(exams) }
    val estimator = remember(buildings) { NavigatorWalkingLegEstimator(buildings) }
    val matrix = remember(buildingsById, estimator) { ReplayTravelTimeMatrix(buildingsById, estimator) }

    fun planFor(label: String, date: LocalDate): DayReplayPlan {
        val inputs = events
            .filter { DayReplayTimelineMapper.isOnDate(it, date, zone) }
            .map { DayReplayTimelineMapper.toStopInput(it, zone, examRooms) }
        return DayReplayEngine.buildPlan(
            label = label,
            date = date,
            inputs = inputs,
            resolveBuilding = { input -> resolveReplayBuilding(input, buildingsById, buildings, aliases) },
            matrix = matrix,
            estimator = estimator
        )
    }

    val primaryPlan = remember(loading, events, buildings, aliases, exams, primaryDate) {
        if (loading) null else planFor("当前 " + primaryDate.toString(), primaryDate)
    }
    val alternatePlan = remember(loading, events, buildings, aliases, exams, alternateDate, alternateEnabled) {
        if (loading || !alternateEnabled) null else planFor("对比 " + alternateDate.toString(), alternateDate)
    }
    val comparison = remember(primaryPlan, alternatePlan) {
        val a = primaryPlan
        val b = alternatePlan
        if (a != null && b != null) DayReplayEngine.compare(a, b) else null
    }

    // 日期切换时把游标归位到当天起点，避免停留在无意义的午夜或上一天尾部。
    LaunchedEffect(primaryDate, primaryPlan?.timelineStartMinute) {
        if (comparisonOnly) return@LaunchedEffect
        val plan = primaryPlan
        cursorMinute = (plan?.timelineStartMinute ?: 8 * 60).toFloat()
    }

    val timelineEnd = primaryPlan?.timelineEndMinute ?: 18 * 60
    LaunchedEffect(playing, speedIndex, timelineEnd, comparisonOnly) {
        if (comparisonOnly) return@LaunchedEffect
        while (playing && isActive) {
            delay(1000L)
            val speed = DAY_REPLAY_SPEEDS[speedIndex]
            val next = cursorMinute + speed
            if (next >= timelineEnd) {
                cursorMinute = timelineEnd.toFloat()
                playing = false
            } else {
                cursorMinute = next
            }
        }
    }

    val playback = remember(comparisonOnly, primaryPlan, cursorMinute) {
        val plan = primaryPlan
        if (comparisonOnly || plan == null) {
            DayReplayPlaybackPosition(DayReplayPhase.EMPTY, cursorMinute, null, null, null, null, null)
        } else {
            DayReplayEngine.playbackPosition(plan, cursorMinute)
        }
    }

    fun boundaries(): List<Int> {
        val plan = primaryPlan ?: return emptyList()
        return plan.stops
            .flatMap { stop -> listOfNotNull(stop.startMinute, stop.endMinute) }
            .distinct()
            .sorted()
    }

    val onAction: (DayReplayUiAction) -> Unit = { action ->
        when (action) {
            DayReplayUiAction.Close -> Unit // 由 Route 层处理返回
            DayReplayUiAction.TogglePlay -> if (!comparisonOnly) {
                // 播到末尾后再次播放从头开始
                if (!playing && cursorMinute >= timelineEnd) {
                    cursorMinute = (primaryPlan?.timelineStartMinute ?: 8 * 60).toFloat()
                }
                playing = !playing
            }
            DayReplayUiAction.StepForward -> {
                playing = false
                val next = boundaries().firstOrNull { it > cursorMinute + 0.5f }
                cursorMinute = (next ?: timelineEnd).toFloat()
            }
            DayReplayUiAction.StepBackward -> {
                playing = false
                val start = (primaryPlan?.timelineStartMinute ?: 8 * 60)
                val previous = boundaries().lastOrNull { it < cursorMinute - 0.5f }
                cursorMinute = (previous ?: start).toFloat()
            }
            DayReplayUiAction.CycleSpeed -> speedIndex = (speedIndex + 1) % DAY_REPLAY_SPEEDS.size
            is DayReplayUiAction.SeekTo -> {
                playing = false
                cursorMinute = action.minute.coerceIn(
                    (primaryPlan?.timelineStartMinute ?: 0).toFloat(),
                    timelineEnd.toFloat()
                )
            }
            is DayReplayUiAction.ShiftPrimaryDay -> {
                playing = false
                primaryDate = primaryDate.plusDays(action.deltaDays)
            }
            is DayReplayUiAction.ShiftAlternateDay -> {
                alternateDate = alternateDate.plusDays(action.deltaDays)
            }
            DayReplayUiAction.ToggleAlternate -> alternateEnabled = !alternateEnabled
            is DayReplayUiAction.ApplyAlternateQuick -> {
                alternateEnabled = true
                alternateDate = primaryDate.plusDays(action.quick.dayOffset)
            }
        }
    }

    val state = DayReplayUiState(
        loading = loading,
        primaryDate = primaryDate,
        alternateEnabled = alternateEnabled,
        alternateDate = alternateDate,
        primaryPlan = primaryPlan,
        alternatePlan = alternatePlan,
        comparison = comparison,
        cursorMinute = cursorMinute,
        playing = playing,
        speedMinutesPerSecond = DAY_REPLAY_SPEEDS[speedIndex],
        playback = playback,
        buildingPoolReady = buildings.isNotEmpty(),
        mapBuildings = if (comparisonOnly) emptyList() else buildings,
        comparisonOnly = comparisonOnly
    )
    return DayReplayAssembly(state = state, onAction = onAction)
}
