package cn.edu.haut.campus.feature.map.replay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSlider as Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.replay.DayReplayAlternateQuick
import cn.edu.haut.campus.feature.map.replay.DayReplayLeg
import cn.edu.haut.campus.feature.map.replay.DayReplayLegStatus
import cn.edu.haut.campus.feature.map.replay.DayReplayPhase
import cn.edu.haut.campus.feature.map.replay.DayReplayPlan
import cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition
import cn.edu.haut.campus.feature.map.replay.DayReplayStop
import cn.edu.haut.campus.feature.map.replay.DayReplayUiAction
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState
import cn.edu.haut.campus.feature.map.ui.components.MapHudControlButton
import cn.edu.haut.campus.feature.map.ui.map.RealCampusTileMap
import kotlin.math.max

/** 分钟-of-day → HH:mm 展示。 */
internal fun formatReplayMinute(minute: Int): String {
    val clamped = minute.coerceIn(0, 2879)
    val hour = (clamped / 60) % 24
    return "%02d:%02d".format(hour, clamped % 60)
}

internal fun formatReplayMinute(minute: Float): String = formatReplayMinute(minute.toInt())

/**
 * 由回放计划推导初始地图视野（WGS-84）。
 *
 * 取首个已解析停靠点楼宇而不是均值中心：跨校区日的均值会落在两校区之间的空白区，
 * 首屏什么都看不到；用户总可以从当天第一个地点出发平移/缩放查看其余部分。
 */
internal fun initialReplayViewportWgs(plan: DayReplayPlan?): Pair<Double, Double> {
    val first = plan?.stops?.firstOrNull { it.building != null }?.building
        ?: return CampusMapNavigator.CAMPUS_CENTER_LAT to CampusMapNavigator.CAMPUS_CENTER_LNG
    return first.latitude to first.longitude
}

internal fun playbackStatusText(playback: DayReplayPlaybackPosition, plan: DayReplayPlan?): String {
    if (plan == null) return "时间流加载中…"
    fun stopAt(index: Int?): DayReplayStop? = index?.let { plan.stops.getOrNull(it) }
    return when (playback.phase) {
        DayReplayPhase.EMPTY -> if (plan.reminders.isNotEmpty()) "这一天只有时间提醒，没有通勤路线" else "这一天没有可回放的事件"
        DayReplayPhase.BEFORE_FIRST -> {
            val first = plan.stops.firstOrNull()
            if (first == null) "这一天没有可回放的事件" else "尚未开始 · 首个事件 " + formatReplayMinute(first.startMinute) + " " + first.title
        }
        DayReplayPhase.IN_EVENT -> {
            val stop = stopAt(playback.stopIndex)
            if (stop == null) {
                "事件中"
            } else {
                val place = stop.building?.shortName ?: "地点未解析"
                "正在：" + stop.title + " · " + place
            }
        }
        DayReplayPhase.WALKING -> {
            val next = stopAt(playback.stopIndex)
            val target = next?.building?.shortName ?: next?.title ?: "下一站"
            "步行前往 " + target
        }
        DayReplayPhase.FREE_GAP -> {
            val next = stopAt(playback.stopIndex)
            if (next != null) "空闲 · 下一事件 " + formatReplayMinute(next.startMinute) + " " + next.title else "空闲"
        }
        DayReplayPhase.AFTER_LAST -> "今日回放结束"
    }
}

/**
 * 一日回放页面（2.5D 底图 + 路线覆盖层 + 播放控制 + 两套课表通勤对比）：
 * - 根容器使用 [XPeachTheme.pageContainerBackground] 透传柔光与 Liquid Glass 底幕；
 * - 加载态采用确定性静态进度（遵守 ReducedMotion，零无限循环动画）；
 * - 全部交互按钮满足 >= 48dp 无障碍触控热区，支持 200% 字号无重叠折行与堆叠；
 * - 经可选 [stateOverride] 完整支持阶段 N 10 态矩阵展示而不改动 [DayReplayUiState]。
 */
@Composable
internal fun DayReplayScreen(
    state: DayReplayUiState,
    onAction: (DayReplayUiAction) -> Unit,
    onClose: () -> Unit,
    stateOverride: CampusViewState? = null,
    simulation: (@Composable (DayReplayUiState, (DayReplayUiAction) -> Unit) -> Unit)? = null,
    onDisable: (() -> Unit)? = null
) {
    val resolvedState: CampusViewState = stateOverride ?: if (state.loading) {
        CampusViewState.Loading(
            title = stringResource(R.string.cis_replay_loading_title),
            description = stringResource(R.string.cis_replay_loading_desc),
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        )
    } else {
        CampusViewState.Content
    }
    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val hasBannerOverlay = resolvedState is CampusViewState.Partial ||
        resolvedState is CampusViewState.Stale ||
        (resolvedState is CampusViewState.Offline && resolvedState.hasCachedContent)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .testTag("day_replay_root")
    ) {
        XPeachTopBar(
            title = stringResource(if (state.comparisonOnly) R.string.cis_map_compare_commutes else R.string.cis_replay_title),
            subtitle = if (state.comparisonOnly) state.primaryDate.toString()
                else stringResource(R.string.cis_replay_subtitle, state.primaryDate.toString()),
            navigationIcon = {
                MapHudControlButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cis_replay_a11y_back),
                    onClick = onClose,
                    modifier = Modifier.testTag("day_replay_back_btn")
                )
            }
        )

        if (hasBannerOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.CardInnerHorizontal, vertical = SpacingTokens.Sm)
            ) {
                CampusStateBanner(state = resolvedState)
            }
        }

        val containerState = if (hasBannerOverlay) CampusViewState.Content else resolvedState
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = if (containerState is CampusViewState.Content) {
                Alignment.TopStart
            } else {
                Alignment.Center
            }
        ) {
            CampusStateContainer(
                state = containerState,
                modifier = if (containerState is CampusViewState.Content) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xl)
                        .navigationBarsPadding()
                }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!state.comparisonOnly) {
                        // 1. 地图区：现有 2.5D 底图 + 透明回放覆盖层
                        DayReplayMapArea(
                            state = state,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(if (isLargeFont) 0.34f else 0.44f)
                        )

                    }
                    // 2. 控制与信息面板（可滚动，含底部导航栏安全区避让）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (isLargeFont) 0.66f else 0.56f)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = SpacingTokens.CardInnerHorizontal,
                                vertical = SpacingTokens.Md
                            )
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                    ) {
                        if (!state.comparisonOnly) {
                            DayReplayPlaybackControls(state = state, onAction = onAction)
                        }
                        DayReplayStatsSection(state = state, isLargeFont = isLargeFont)
                        DayReplayDateSection(state = state, onAction = onAction)
                        simulation?.invoke(state, onAction)
                        state.primaryPlan?.let { DayReplayStopsSection(it, alternate = false) }
                        state.alternatePlan?.let { DayReplayStopsSection(it, alternate = true) }
                        if (onDisable != null && !state.comparisonOnly) {
                            CampusTextButton(
                                label = stringResource(R.string.cis_map_disable_replay),
                                onClick = onDisable,
                                modifier = Modifier.testTag("day_replay_disable")
                            )
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.Xl))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayReplayStopsSection(state: DayReplayUiState) {
    state.primaryPlan?.let { DayReplayStopsSection(it, alternate = false) }
    state.alternatePlan?.let { DayReplayStopsSection(it, alternate = true) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayReplayMapArea(state: DayReplayUiState, modifier: Modifier = Modifier) {
    val initialWgs = remember(state.primaryPlan) { initialReplayViewportWgs(state.primaryPlan) }
    val initialGcj = remember(initialWgs) { CampusMapNavigator.wgs84ToGcj02(initialWgs.first, initialWgs.second) }
    var centerLatGcj by remember(state.primaryDate, initialGcj) { mutableStateOf(initialGcj.first) }
    var centerLonGcj by remember(state.primaryDate, initialGcj) { mutableStateOf(initialGcj.second) }
    var zoom by remember(state.primaryDate) { mutableFloatStateOf(16.25f) }

    val statusText = playbackStatusText(state.playback, state.primaryPlan)
    val cursorText = formatReplayMinute(state.cursorMinute)
    val stopCount = state.primaryPlan?.stops?.size ?: 0
    val mapA11yDesc = stringResource(
        R.string.cis_replay_a11y_map_canvas,
        state.primaryDate.toString(),
        stopCount,
        statusText
    )
    val mapA11yState = if (state.alternateEnabled) {
        stringResource(R.string.cis_replay_a11y_map_state_compare, state.alternateDate.toString(), cursorText)
    } else {
        stringResource(R.string.cis_replay_a11y_map_state_single, cursorText)
    }

    Box(
        modifier = modifier
            .testTag("day_replay_map_canvas")
            .semantics {
                contentDescription = mapA11yDesc
                stateDescription = mapA11yState
            }
    ) {
        RealCampusTileMap(
            buildings = state.mapBuildings,
            selectedBuilding = null,
            userLocation = null,
            deviceHeadingDegrees = null,
            navigationPlan = null,
            centerLatGcj = centerLatGcj,
            centerLonGcj = centerLonGcj,
            zoom = zoom,
            gisDataset = null,
            onViewportChange = { lat, lon, z ->
                centerLatGcj = lat
                centerLonGcj = lon
                zoom = z
            },
            onSelectBuilding = {}
        )
        DayReplayRouteOverlay(
            data = DayReplayOverlayData(
                primaryPlan = state.primaryPlan,
                alternatePlan = state.alternatePlan,
                playback = state.playback
            ),
            centerLatGcj = centerLatGcj,
            centerLonGcj = centerLonGcj,
            zoom = zoom
        )
        // 顶部状态 HUD：走 hudSurfaceColor 锁定不透明度 >= 0.62f，200% 字号自动折行
        XPeachGlassSurface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
                .fillMaxWidth()
                .testTag("day_replay_status_hud"),
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                ReducedAnimatedContent(
                    targetState = statusText,
                    label = "dayReplayStatusText"
                ) { currentStatus ->
                    Text(
                        text = currentStatus,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                XPeachStatusBadge(text = cursorText)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayReplayPlaybackControls(state: DayReplayUiState, onAction: (DayReplayUiAction) -> Unit) {
    val playLabel = stringResource(if (state.playing) R.string.cis_replay_action_pause else R.string.cis_replay_action_play)
    val playStateDesc = stringResource(
        if (state.playing) R.string.cis_replay_a11y_play_state_playing else R.string.cis_replay_a11y_play_state_paused
    )
    val speedInt = state.speedMinutesPerSecond.toInt()
    val speedLabel = stringResource(R.string.cis_replay_speed_label, speedInt)
    val speedA11y = stringResource(R.string.cis_replay_a11y_speed, speedInt)

    val start = state.timelineStartMinute.toFloat()
    val end = max(state.timelineEndMinute.toFloat(), start + 1f)
    val startLabel = formatReplayMinute(start.toInt())
    val endLabel = formatReplayMinute(end.toInt())
    val cursorLabel = formatReplayMinute(state.cursorMinute)
    val sliderA11y = stringResource(R.string.cis_replay_a11y_slider, cursorLabel, startLabel, endLabel)

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_replay_action_prev_stop),
                    leadingIcon = Icons.Default.SkipPrevious,
                    onClick = { onAction(DayReplayUiAction.StepBackward) },
                    modifier = Modifier.testTag("day_replay_step_back")
                )
                if (state.playing) {
                    CampusPrimaryButton(
                        label = playLabel,
                        leadingIcon = Icons.Default.Pause,
                        onClick = { onAction(DayReplayUiAction.TogglePlay) },
                        modifier = Modifier
                            .testTag("day_replay_play_toggle")
                            .semantics { stateDescription = playStateDesc }
                    )
                } else {
                    CampusTonalButton(
                        label = playLabel,
                        leadingIcon = Icons.Default.PlayArrow,
                        onClick = { onAction(DayReplayUiAction.TogglePlay) },
                        modifier = Modifier
                            .testTag("day_replay_play_toggle")
                            .semantics { stateDescription = playStateDesc }
                    )
                }
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_replay_action_next_stop),
                    leadingIcon = Icons.Default.SkipNext,
                    onClick = { onAction(DayReplayUiAction.StepForward) },
                    modifier = Modifier.testTag("day_replay_step_forward")
                )
                CampusTextButton(
                    label = speedLabel,
                    contentDescription = speedA11y,
                    onClick = { onAction(DayReplayUiAction.CycleSpeed) },
                    modifier = Modifier.testTag("day_replay_speed_btn")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = startLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Slider(
                    value = state.cursorMinute.coerceIn(start, end),
                    onValueChange = { onAction(DayReplayUiAction.SeekTo(it)) },
                    valueRange = start..end,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("day_replay_timeline_slider")
                        .semantics { contentDescription = sliderA11y }
                )
                Text(
                    text = endLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayReplayDateSection(state: DayReplayUiState, onAction: (DayReplayUiAction) -> Unit) {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = stringResource(R.string.cis_replay_section_date_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_replay_date_primary_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    IconButton(
                        onClick = { onAction(DayReplayUiAction.ShiftPrimaryDay(-1)) },
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive
                            )
                            .testTag("day_replay_prev_day_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cis_replay_a11y_prev_primary_day),
                            tint = XPeachTheme.readablePrimary
                        )
                    }
                    Text(
                        text = state.primaryDate.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { onAction(DayReplayUiAction.ShiftPrimaryDay(1)) },
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive
                            )
                            .testTag("day_replay_next_day_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cis_replay_a11y_next_primary_day),
                            tint = XPeachTheme.readablePrimary
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_replay_compare_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                XPeachFilterPill(
                    label = stringResource(
                        if (state.alternateEnabled) R.string.cis_replay_compare_on else R.string.cis_replay_compare_off
                    ),
                    selected = state.alternateEnabled,
                    onClick = { onAction(DayReplayUiAction.ToggleAlternate) },
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive
                        )
                        .testTag("day_replay_compare_toggle")
                )
            }

            ReducedAnimatedVisibility(
                visible = state.alternateEnabled,
                label = "dayReplayAlternateDatePanel"
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = stringResource(R.string.cis_replay_date_alternate_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            IconButton(
                                onClick = { onAction(DayReplayUiAction.ShiftAlternateDay(-1)) },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = TouchTargetTokens.MinInteractive
                                    )
                                    .testTag("day_replay_prev_alt_day_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cis_replay_a11y_prev_alternate_day),
                                    tint = XPeachTheme.readablePrimary
                                )
                            }
                            Text(
                                text = state.alternateDate.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { onAction(DayReplayUiAction.ShiftAlternateDay(1)) },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = TouchTargetTokens.MinInteractive
                                    )
                                    .testTag("day_replay_next_alt_day_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cis_replay_a11y_next_alternate_day),
                                    tint = XPeachTheme.readablePrimary
                                )
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        DayReplayAlternateQuick.entries.forEach { quick ->
                            XPeachFilterPill(
                                label = quick.label,
                                selected = state.alternateDate == state.primaryDate.plusDays(quick.dayOffset),
                                onClick = { onAction(DayReplayUiAction.ApplyAlternateQuick(quick)) },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = TouchTargetTokens.MinInteractive
                                    )
                                    .testTag("day_replay_quick_${quick.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayReplayStatsSection(state: DayReplayUiState, isLargeFont: Boolean) {
    val primary = state.primaryPlan ?: return
    val alternate = state.alternatePlan
    val primaryCol = stringResource(R.string.cis_replay_stats_col_primary)
    val alternateCol = stringResource(R.string.cis_replay_stats_col_alternate)
    val deltaCol = stringResource(R.string.cis_replay_stats_col_delta)

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_replay_stats_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .testTag("day_replay_stats_title")
                        .semantics { heading() }
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.ESTIMATED,
                    compact = true,
                    detailHint = stringResource(R.string.cis_replay_stats_provenance_detail),
                    modifier = Modifier.testTag("day_replay_stats_provenance_badge")
                )
            }

            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(SpacingTokens.WellPadding)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    if (!isLargeFont) {
                        DayReplayStatsTableRow(
                            label = stringResource(R.string.cis_replay_stats_col_metric),
                            primary = primaryCol,
                            alternate = if (alternate != null) alternateCol else null,
                            delta = if (state.comparison != null) deltaCol else null,
                            deltaSign = 0,
                            isHeader = true
                        )
                    }

                    DayReplayStatsMetric(
                        label = stringResource(R.string.cis_replay_stats_walk_distance),
                        primary = formatMeters(primary.stats.walkMeters),
                        alternate = alternate?.let { formatMeters(it.stats.walkMeters) },
                        delta = state.comparison?.let { formatSignedMeters(it.deltaMeters) },
                        deltaSign = state.comparison?.deltaMeters ?: 0,
                        primaryColLabel = primaryCol,
                        alternateColLabel = alternateCol,
                        deltaColLabel = deltaCol,
                        stacked = isLargeFont
                    )
                    DayReplayStatsMetric(
                        label = stringResource(R.string.cis_replay_stats_walk_time),
                        primary = stringResource(R.string.cis_replay_stats_minutes_value, primary.stats.walkMinutes),
                        alternate = alternate?.let {
                            stringResource(R.string.cis_replay_stats_minutes_value, it.stats.walkMinutes)
                        },
                        delta = state.comparison?.let { formatSignedMinutes(it.deltaMinutes) },
                        deltaSign = state.comparison?.deltaMinutes ?: 0,
                        primaryColLabel = primaryCol,
                        alternateColLabel = alternateCol,
                        deltaColLabel = deltaCol,
                        stacked = isLargeFont
                    )
                    DayReplayStatsMetric(
                        label = stringResource(R.string.cis_replay_stats_crossings),
                        primary = stringResource(R.string.cis_replay_stats_crossings_value, primary.stats.buildingCrossings),
                        alternate = alternate?.let {
                            stringResource(R.string.cis_replay_stats_crossings_value, it.stats.buildingCrossings)
                        },
                        delta = state.comparison?.let { formatSignedCount(it.deltaCrossings) },
                        deltaSign = state.comparison?.deltaCrossings ?: 0,
                        primaryColLabel = primaryCol,
                        alternateColLabel = alternateCol,
                        deltaColLabel = deltaCol,
                        stacked = isLargeFont
                    )
                }
            }

            val caveats = buildList {
                if (primary.stats.crossCampusLegs > 0) {
                    add(stringResource(R.string.cis_replay_stats_caveat_cross_campus, primary.stats.crossCampusLegs))
                }
                if (primary.stats.unresolvedLegs > 0) {
                    add(stringResource(R.string.cis_replay_stats_caveat_unresolved_legs, primary.stats.unresolvedLegs))
                }
                if (primary.unresolvedStopCount > 0) {
                    add(stringResource(R.string.cis_replay_stats_caveat_unresolved_stops, primary.unresolvedStopCount))
                }
            }
            caveats.forEach { hint ->
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.onWarnContainer
                )
            }
            if (alternate == null) {
                Text(
                    text = stringResource(R.string.cis_replay_stats_compare_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayReplayStatsMetric(
    label: String,
    primary: String,
    alternate: String?,
    delta: String?,
    deltaSign: Int,
    primaryColLabel: String,
    alternateColLabel: String,
    deltaColLabel: String,
    stacked: Boolean
) {
    val deltaColor = when {
        deltaSign < 0 -> XPeachTheme.onSuccessContainer
        deltaSign > 0 -> XPeachTheme.onWarnContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = "$primaryColLabel：$primary",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (alternate != null) {
                    Text(
                        text = "$alternateColLabel：$alternate",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (delta != null) {
                    Text(
                        text = "$deltaColLabel：$delta",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = deltaColor
                    )
                }
            }
        }
    } else {
        DayReplayStatsTableRow(
            label = label,
            primary = primary,
            alternate = alternate,
            delta = delta,
            deltaSign = deltaSign,
            isHeader = false
        )
    }
}

@Composable
private fun DayReplayStatsTableRow(
    label: String,
    primary: String,
    alternate: String?,
    delta: String?,
    deltaSign: Int,
    isHeader: Boolean
) {
    val textColor = if (isHeader) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val fontWeight = if (isHeader) FontWeight.Medium else FontWeight.SemiBold
    val deltaColor = when {
        isHeader -> MaterialTheme.colorScheme.onSurfaceVariant
        deltaSign < 0 -> XPeachTheme.onSuccessContainer
        deltaSign > 0 -> XPeachTheme.onWarnContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isHeader) FontWeight.Medium else FontWeight.Normal,
            color = textColor,
            modifier = Modifier.weight(1.2f)
        )
        Text(
            text = primary,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = fontWeight,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
        if (alternate != null) {
            Text(
                text = alternate,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isHeader) FontWeight.Medium else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
        if (delta != null) {
            Text(
                text = delta,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = deltaColor,
                modifier = Modifier.weight(0.9f)
            )
        }
    }
}

@Composable
private fun DayReplayStopsSection(plan: DayReplayPlan, alternate: Boolean) {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = if (alternate) stringResource(R.string.cis_replay_alternate_stops, plan.date.toString())
                    else stringResource(R.string.cis_replay_stops_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (plan.stops.isEmpty() && plan.reminders.isEmpty()) {
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.cis_replay_stops_empty_title),
                        description = stringResource(R.string.cis_replay_stops_empty_desc)
                    ),
                    compact = true
                )
            } else {
                plan.stops.forEachIndexed { index, stop ->
                    DayReplayStopRow(index = index + 1, stop = stop)
                    plan.legs.firstOrNull { it.fromStopIndex == index }?.let { leg ->
                        DayReplayLegRow(leg = leg)
                    }
                }
            }
            if (plan.reminders.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_replay_reminders),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                plan.reminders.forEach { item ->
                    Text(
                        text = stringResource(
                            R.string.cis_replay_reminder_item,
                            formatReplayMinute(item.startMinute),
                            localizedTimelineKindLabel(item.kind),
                            item.title
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayReplayStopRow(index: Int, stop: DayReplayStop) {
    val timeRange = if (stop.endMinute != null) {
        formatReplayMinute(stop.startMinute) + "–" + formatReplayMinute(stop.endMinute)
    } else {
        formatReplayMinute(stop.startMinute)
    }
    val kindLabel = localizedTimelineKindLabel(stop.kind)
    val placeText = stop.building?.let { building ->
        building.shortName + (stop.rawRoom?.let { room -> " · $room" } ?: "")
    } ?: stop.rawRoom?.let { room ->
        stringResource(R.string.cis_replay_place_unresolved_with_room, room)
    } ?: stringResource(R.string.cis_replay_place_unresolved)

    val stopA11y = stringResource(
        R.string.cis_replay_a11y_stop_item,
        index,
        timeRange,
        stop.title,
        placeText,
        kindLabel
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SpacingTokens.Xs)
            .semantics(mergeDescendants = true) {
                contentDescription = stopA11y
            },
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Box(
            modifier = Modifier
                .padding(top = SpacingTokens.Xxs)
                .size(SizeTokens.Size24)
                .clip(CircleShape)
                .background(
                    if (stop.building != null) MaterialTheme.colorScheme.primaryContainer
                    else XPeachTheme.dangerContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = index.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (stop.building != null) XPeachTheme.readablePrimary else XPeachTheme.onDangerContainer,
                maxLines = 1,
                softWrap = false
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
            ) {
                Text(
                    text = timeRange,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                XPeachStatusDotText(
                    text = kindLabel,
                    dotColor = if (stop.building != null) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.error
                )
            }
            Text(
                text = stop.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = placeText,
                style = MaterialTheme.typography.bodySmall,
                color = if (stop.building == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DayReplayLegRow(leg: DayReplayLeg) {
    val text = when (leg.status) {
        DayReplayLegStatus.WALK -> stringResource(
            R.string.cis_replay_leg_walk,
            leg.minutes ?: 0,
            formatMeters(leg.distanceMeters ?: 0)
        )
        DayReplayLegStatus.SAME_BUILDING -> stringResource(R.string.cis_replay_leg_same_building)
        DayReplayLegStatus.CROSS_CAMPUS -> stringResource(R.string.cis_replay_leg_cross_campus)
        DayReplayLegStatus.UNRESOLVED -> stringResource(R.string.cis_replay_leg_unresolved)
    }
    val tint = when (leg.status) {
        DayReplayLegStatus.WALK -> XPeachTheme.readablePrimary
        DayReplayLegStatus.CROSS_CAMPUS -> XPeachTheme.onWarnContainer
        DayReplayLegStatus.UNRESOLVED -> MaterialTheme.colorScheme.error
        DayReplayLegStatus.SAME_BUILDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val container = when (leg.status) {
        DayReplayLegStatus.WALK -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        DayReplayLegStatus.CROSS_CAMPUS -> XPeachTheme.warnContainer.copy(alpha = 0.65f)
        DayReplayLegStatus.UNRESOLVED -> XPeachTheme.dangerContainer.copy(alpha = 0.65f)
        DayReplayLegStatus.SAME_BUILDING -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SpacingTokens.Xxxl)
            .clip(RoundedCornerShape(RadiusTokens.Sm))
            .background(container)
            .padding(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Xs)
            .semantics(mergeDescendants = true) {}
    ) {
        Text(
            text = "↓ $text",
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}

@Composable
private fun localizedTimelineKindLabel(kind: TimelineKind): String = when (kind) {
    TimelineKind.COURSE -> stringResource(R.string.cis_replay_kind_course)
    TimelineKind.EXAM -> stringResource(R.string.cis_replay_kind_exam)
    TimelineKind.PRACTICE -> stringResource(R.string.cis_replay_kind_practice)
    TimelineKind.PERSONAL -> stringResource(R.string.cis_replay_kind_personal)
    TimelineKind.TASK_DUE -> stringResource(R.string.cis_replay_kind_task_due)
    TimelineKind.GROUP_MEETING -> stringResource(R.string.cis_replay_kind_group_meeting)
    TimelineKind.REVIEW_BLOCK -> stringResource(R.string.cis_replay_kind_review_block)
    TimelineKind.FOCUS -> stringResource(R.string.cis_replay_kind_focus)
    TimelineKind.RESERVATION -> stringResource(R.string.cis_replay_kind_reservation)
    TimelineKind.PROCEDURE_STEP -> stringResource(R.string.cis_replay_kind_procedure_step)
    TimelineKind.OPPORTUNITY_MILESTONE -> stringResource(R.string.cis_replay_kind_opportunity_milestone)
    TimelineKind.DORM_DUTY -> stringResource(R.string.cis_replay_kind_dorm_duty)
}

internal fun formatMeters(meters: Int): String = when {
    meters >= 1000 -> "%.1f".format(meters / 1000.0) + " 公里"
    else -> meters.toString() + " 米"
}

internal fun formatSignedMeters(delta: Int): String = when {
    delta == 0 -> "±0"
    delta > 0 -> "+" + formatMeters(delta)
    else -> "-" + formatMeters(-delta)
}

internal fun formatSignedMinutes(delta: Int): String = when {
    delta == 0 -> "±0"
    delta > 0 -> "+" + delta + " 分钟"
    else -> delta.toString() + " 分钟"
}

internal fun formatSignedCount(delta: Int): String = when {
    delta == 0 -> "±0"
    delta > 0 -> "+" + delta + " 次"
    else -> delta.toString() + " 次"
}
