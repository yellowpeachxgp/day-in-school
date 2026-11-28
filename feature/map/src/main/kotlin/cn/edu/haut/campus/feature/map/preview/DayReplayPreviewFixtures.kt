package cn.edu.haut.campus.feature.map.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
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
}

@Composable
internal fun DayReplayPreviewScenario(state: DayReplayUiState) {
    HautCampusTheme {
        DayReplayScreen(state = state, onAction = {}, onClose = {})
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
