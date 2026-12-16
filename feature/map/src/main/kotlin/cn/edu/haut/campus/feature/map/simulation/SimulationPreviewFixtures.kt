package cn.edu.haut.campus.feature.map.simulation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import cn.edu.haut.campus.feature.map.replay.DayReplayUiAction
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState

/** 与现有回放共用离线夹具。只交给预览和界面用例，不作为用户的课程或地图数据。 */
internal object SimulationPreviewFixtures {
    val replay get() = DayReplayPreviewFixtures.content
    val compare get() = DayReplayPreviewFixtures.comparison
    val missing get() = DayReplayPreviewFixtures.unresolved
    val empty get() = DayReplayPreviewFixtures.emptyDay
    val loading get() = DayReplayPreviewFixtures.loading
}

@Composable
internal fun SimulationPreviewContent(
    state: DayReplayUiState,
    compare: Boolean,
    onAction: (DayReplayUiAction) -> Unit = {},
) {
    CampusPreviewHarness(reduceMotion = true) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SimulationPanel(state, compare, onAction)
        }
    }
}

@Preview(name = "通勤情景入口", widthDp = 412, showBackground = true)
@Composable
private fun ComparisonEntryPreview() {
    SimulationPreviewContent(SimulationPreviewFixtures.compare, true)
}

@Preview(name = "片区三维与路网", widthDp = 412, heightDp = 900, showBackground = true)
@Composable
private fun DistrictScenePreview() {
    CampusPreviewHarness(reduceMotion = true) {
        val scenario = WalkScenario(rain = true, closedRoad = "4教北侧通道")
        val state = SimulationPreviewFixtures.replay
        val router = DistrictRouter(scenario)
        val day = router.simulate(state.primaryPlan?.stops.orEmpty())
        DistrictScene(day, state.cursorMinute, scenario, DistrictDirectory(), state.mapBuildings, null, false, null)
    }
}
