package cn.edu.haut.campus.feature.map.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.solver.PrecomputedTravelTimeMatrix
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TravelPair
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.replay.DayReplayEngine
import cn.edu.haut.campus.feature.map.replay.DayReplayPhase
import cn.edu.haut.campus.feature.map.replay.DayReplayPlan
import cn.edu.haut.campus.feature.map.replay.DayReplayStopInput
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState
import cn.edu.haut.campus.feature.map.replay.WalkingLegEstimate
import cn.edu.haut.campus.feature.map.replay.ui.DayReplayScreen
import java.time.LocalDate

/**
 * 一日回放 Preview/Roborazzi 状态矩阵夹具。
 *
 * 夹具用真实引擎从确定性输入构建计划（步行估计为直线两折点的固定值），
 * 不访问 Repository、定位、网络或瓦片缓存；覆盖加载/内容/步行中/对比/空天/未解析/跨校区矩阵。
 */
internal object DayReplayPreviewFixtures {
    private val verifiedAt = LocalDate.of(2026, 1, 15)
    val date: LocalDate = LocalDate.of(2026, 11, 30)
    val alternateDate: LocalDate = LocalDate.of(2026, 12, 7)

    private fun building(id: String, campusId: String, name: String, short: String, lat: Double, lon: Double) = Building(
        id = id,
        campusId = campusId,
        name = name,
        shortName = short,
        latitude = lat,
        longitude = lon,
        category = CampusCategory.TEACHING_BUILDING,
        entrances = listOf("正门"),
        description = "夹具楼宇",
        verifiedAt = verifiedAt
    )

    val teaching3 = building("b_t3", "lianhuajie", "3号教学楼", "3教", 34.83135, 113.54435)
    val teaching4 = building("b_t4", "lianhuajie", "4号教学楼", "4教", 34.83210, 113.54510)
    val library = building("b_lib", "lianhuajie", "图书馆", "图书馆", 34.83192, 113.54372)
    val songshanTeaching = building("b_ss_t1", "songshanlu", "嵩山路1号教学楼", "嵩山1教", 34.74085, 113.61935)
    val fixtureBuildings = listOf(teaching3, teaching4, library, songshanTeaching)

    private fun course(id: String, title: String, start: Int, end: Int, buildingId: String?, room: String?) =
        DayReplayStopInput(
            eventId = "course:$id",
            kind = TimelineKind.COURSE,
            title = title,
            startMinute = start,
            endMinute = end,
            rawRoom = room,
            buildingIdHint = buildingId,
            status = EventStatus.SCHEDULED
        )

    private val straightEstimator = object : cn.edu.haut.campus.feature.map.replay.WalkingLegEstimator {
        override fun estimate(from: Building, to: Building): WalkingLegEstimate {
            val cross = from.id != to.id
            return WalkingLegEstimate(
                distanceMeters = if (cross) 260 else 0,
                minutes = if (cross) 4 else 0,
                waypoints = listOf(
                    from.latitude to from.longitude,
                    (from.latitude + to.latitude) / 2.0 to to.longitude,
                    to.latitude to to.longitude
                )
            )
        }
    }

    private fun fixtureMatrix(): PrecomputedTravelTimeMatrix {
        val entries = mutableMapOf<TravelPair, TravelTimeEstimate>()
        fun loc(b: Building) = SolverLocation(buildingId = b.id)
        val sameCampus = listOf(teaching3, teaching4, library)
        sameCampus.forEach { a ->
            sameCampus.forEach { b ->
                if (a.id != b.id) entries[TravelPair(loc(a), loc(b))] = TravelTimeEstimate.Reachable(4)
            }
        }
        sameCampus.forEach { a ->
            entries[TravelPair(loc(a), loc(songshanTeaching))] = TravelTimeEstimate.NotWithinBreak
            entries[TravelPair(loc(songshanTeaching), loc(a))] = TravelTimeEstimate.NotWithinBreak
        }
        return PrecomputedTravelTimeMatrix(entries = entries, missing = TravelTimeEstimate.Unknown)
    }

    private fun buildFixturePlan(label: String, date: LocalDate, inputs: List<DayReplayStopInput>): DayReplayPlan {
        val byId = fixtureBuildings.associateBy { it.id }
        return DayReplayEngine.buildPlan(
            label = label,
            date = date,
            inputs = inputs,
            resolveBuilding = { input -> input.buildingIdHint?.let(byId::get) },
            matrix = fixtureMatrix(),
            estimator = straightEstimator
        )
    }

    /** 普通教学日：3教 → 4教 → 图书馆自习（个人日程），含一次跨楼步行。 */
    val contentPlan: DayReplayPlan = buildFixturePlan(
        label = "当前 $date",
        date = date,
        inputs = listOf(
            course("c1", "高等数学（上）", 8 * 60, 9 * 60 + 40, "b_t3", "3教3201"),
            course("c2", "大学英语", 10 * 60, 11 * 60 + 40, "b_t4", "4教2105"),
            course("c3", "图书馆自习", 14 * 60, 16 * 60, "b_lib", null)
        )
    )

    /** 对比日：全部课程都在 3 教，零跨楼；用于凸显通勤差异。 */
    val alternatePlan: DayReplayPlan = buildFixturePlan(
        label = "对比 $alternateDate",
        date = alternateDate,
        inputs = listOf(
            course("c1", "高等数学（上）", 8 * 60, 9 * 60 + 40, "b_t3", "3教3201"),
            course("c2", "线性代数", 10 * 60, 11 * 60 + 40, "b_t3", "3教1102"),
            course("c3", "物理实验", 14 * 60, 15 * 60 + 40, "b_t4", "4教4301")
        )
    )

    /** 含跨校区衔接与未解析教室的边缘日：跨校区段计入跨楼但不计步行，未解析段单独计数。 */
    val unresolvedPlan: DayReplayPlan = buildFixturePlan(
        label = "当前 $date",
        date = date,
        inputs = listOf(
            course("c1", "高等数学（上）", 8 * 60, 9 * 60 + 40, "b_t3", "3教3201"),
            course("c2", "嵩山路实践课", 10 * 60, 11 * 60 + 30, "b_ss_t1", "嵩山1教203"),
            course("cX", "临时调课讲座", 14 * 60, 15 * 60 + 30, null, "待定教室")
        )
    )

    private fun playbackInEvent(plan: DayReplayPlan): cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition =
        DayReplayEngine.playbackPosition(plan, 8 * 60f + 30f)

    private fun playbackWalking(plan: DayReplayPlan): cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition =
        DayReplayEngine.playbackPosition(plan, 9 * 60f + 58f)

    private fun stateOf(
        loading: Boolean = false,
        primaryPlan: DayReplayPlan?,
        alternatePlan: DayReplayPlan? = null,
        playback: cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition,
        cursorMinute: Float,
        playing: Boolean = false
    ): DayReplayUiState = DayReplayUiState(
        loading = loading,
        primaryDate = date,
        alternateEnabled = alternatePlan != null,
        alternateDate = alternateDate,
        primaryPlan = primaryPlan,
        alternatePlan = alternatePlan,
        comparison = if (primaryPlan != null && alternatePlan != null) {
            DayReplayEngine.compare(primaryPlan, alternatePlan)
        } else {
            null
        },
        cursorMinute = cursorMinute,
        playing = playing,
        speedMinutesPerSecond = 15f,
        playback = playback,
        buildingPoolReady = true,
        mapBuildings = fixtureBuildings
    )

    val loading: DayReplayUiState = DayReplayUiState(
        loading = true,
        primaryDate = date,
        alternateEnabled = false,
        alternateDate = alternateDate,
        primaryPlan = null,
        alternatePlan = null,
        comparison = null,
        cursorMinute = 8 * 60f,
        playing = false,
        speedMinutesPerSecond = 15f,
        playback = cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition(
            DayReplayPhase.EMPTY, 8 * 60f, null, null, null, null, null
        ),
        buildingPoolReady = false,
        mapBuildings = emptyList()
    )

    val content: DayReplayUiState = stateOf(
        primaryPlan = contentPlan,
        playback = playbackInEvent(contentPlan),
        cursorMinute = 8 * 60f + 30f
    )

    val walking: DayReplayUiState = stateOf(
        primaryPlan = contentPlan,
        playback = playbackWalking(contentPlan),
        cursorMinute = 9 * 60f + 58f,
        playing = true
    )

    val comparison: DayReplayUiState = stateOf(
        primaryPlan = contentPlan,
        alternatePlan = alternatePlan,
        playback = playbackInEvent(contentPlan),
        cursorMinute = 8 * 60f + 30f
    )

    val comparisonOnly = comparison.copy(comparisonOnly = true, mapBuildings = emptyList())

    val emptyDay: DayReplayUiState = stateOf(
        primaryPlan = buildFixturePlan("当前 $date", date, emptyList()),
        playback = cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition(
            DayReplayPhase.EMPTY, 12 * 60f, null, null, null, null, null
        ),
        cursorMinute = 12 * 60f
    )

    val unresolved: DayReplayUiState = stateOf(
        primaryPlan = unresolvedPlan,
        playback = playbackInEvent(unresolvedPlan),
        cursorMinute = 8 * 60f + 30f
    )

    val matrix: Map<String, DayReplayUiState> = linkedMapOf(
        "content" to content,
        "walking" to walking,
        "comparison" to comparison,
        "empty_day" to emptyDay,
        "unresolved" to unresolved,
        "loading" to loading
    )

    /** 阶段 N 增量追加的完整 10+1 态预览字典（不改动阶段 S 的 matrix 与 6 项具名 fixture）。 */
    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在读取当日时间流…",
            description = "正在整理课程、考场与日程地点并估算校园步行路径。",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "当日暂无可回放事件",
            description = "这一天没有课程、考试或日程，可切换到其他教学日查看校园动线。",
            primaryAction = CampusStateAction("切换前一天", onClick = {})
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分日程地点暂未解析",
            description = "已解析课程已绘制路线；未解析教室与跨校区衔接段已单独标示，未并入步行估算。",
            provenanceKind = ProvenanceBadgeKind.ESTIMATED,
            primaryAction = CampusStateAction("去校对地点", onClick = {})
        ),
        "stale" to CampusViewState.Stale(
            title = "课表与校园路网缓存较旧",
            description = "当前回放基于离线缓存时间流生成，调课变动建议刷新课表后再比对。",
            lastUpdatedText = "2026-11-20",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        ),
        "error_retryable" to CampusViewState.Error(
            title = "时间流读取暂时失败",
            description = "本地时间流索引正在重建，可稍后重试重新生成当日路线。",
            retryable = true,
            primaryAction = CampusStateAction("重试", onClick = {}),
            secondaryAction = CampusStateAction("返回地图", onClick = {})
        ),
        "error_terminal" to CampusViewState.Error(
            title = "回放路网数据格式异常",
            description = "当前校园路网快照校验失败，请前往学校中心重新拉取或切回默认校区。",
            retryable = false,
            secondaryAction = CampusStateAction("前往学校中心", onClick = {})
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "如需叠加当前位置请开启定位",
            description = "一日回放默认仅在本机基于课表推演，不依赖实时定位；授权后可叠加当前所在位置。",
            permissionSummary = "仅本机渲染，不上传历史轨迹",
            primaryAction = CampusStateAction("前往授权", onClick = {}),
            secondaryAction = CampusStateAction("继续离线回放", onClick = {})
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "登录并同步课表后可回放全天动线",
            description = "当前账号尚未同步课表数据；登录后仅在本机只读构建每日时间流与通勤对比。",
            primaryAction = CampusStateAction("去登录", onClick = {}),
            secondaryAction = CampusStateAction("返回校园页", onClick = {})
        ),
        "offline" to CampusViewState.Offline(
            title = "当前离线，正基于本机缓存回放",
            description = "离线状态下仍可使用本机课表与参考路网回放动线并对比通勤。",
            hasCachedContent = true,
            primaryAction = CampusStateAction("重试连接", onClick = {})
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前学校暂未提供校园路网包",
            description = "诚实提示：当前学校尚未收录楼宇坐标数据包，暂不支持地图一日回放。",
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = CampusStateAction("切换学校", onClick = {})
        )
    )
}

@Composable
internal fun DayReplayPreviewScenario(state: DayReplayUiState) {
    HautCampusTheme {
        DayReplayScreen(state = state, onAction = {}, onClose = {})
    }
}

@Composable
internal fun DayReplayStageNPreviewHarness(
    state: DayReplayUiState,
    stateOverride: CampusViewState? = null,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
        uiDesignStyleKey = uiDesignStyleKey,
        themePaletteKey = themePaletteKey
    ) {
        DayReplayScreen(
            state = state,
            onAction = {},
            onClose = {},
            stateOverride = stateOverride
        )
    }
}

@Preview(name = "day-replay-content", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewContent() = DayReplayPreviewScenario(DayReplayPreviewFixtures.content)

@Preview(name = "day-replay-comparison", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewComparison() = DayReplayPreviewScenario(DayReplayPreviewFixtures.comparison)

@Preview(name = "day-replay-unresolved", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewUnresolved() = DayReplayPreviewScenario(DayReplayPreviewFixtures.unresolved)

@Preview(name = "day-replay-empty", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewEmpty() = DayReplayPreviewScenario(DayReplayPreviewFixtures.emptyDay)

@Preview(name = "day-replay-content-dark", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewContentDark() = DayReplayStageNPreviewHarness(
    state = DayReplayPreviewFixtures.content,
    darkTheme = true
)

@Preview(name = "day-replay-comparison-font200", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
internal fun DayReplayPreviewComparisonFont200() = DayReplayStageNPreviewHarness(
    state = DayReplayPreviewFixtures.comparison,
    fontScale = 2f
)

@Preview(name = "day-replay-content-liquid-glass-dark", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewLiquidGlassDark() = DayReplayStageNPreviewHarness(
    state = DayReplayPreviewFixtures.content,
    darkTheme = true,
    uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
    themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
)

@Preview(name = "day-replay-state-stale-light", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun DayReplayPreviewStateStaleLight() = DayReplayStageNPreviewHarness(
    state = DayReplayPreviewFixtures.content,
    stateOverride = DayReplayPreviewFixtures.stageNViewStates.getValue("stale")
)
