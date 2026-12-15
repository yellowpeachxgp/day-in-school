package cn.edu.haut.campus.feature.map.replay

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.feature.map.replay.ui.DayReplayScreen

/** 一日回放装配边界：组合 Timeline 投影、回放状态机与骨架屏；Close 动作由 Route 层兑现。 */
@Composable
internal fun DayReplayRoute(
    repository: CampusRepository,
    comparisonOnly: Boolean,
    simulation: (@Composable (DayReplayUiState, (DayReplayUiAction) -> Unit) -> Unit)? = null,
    onDisable: () -> Unit,
    onClose: () -> Unit
) {
    val assembly = rememberDayReplayAssembly(repository, comparisonOnly)
    BackHandler(onBack = onClose)
    DayReplayScreen(
        state = assembly.state,
        onAction = { action ->
            when (action) {
                DayReplayUiAction.Close -> onClose()
                else -> assembly.onAction(action)
            }
        },
        simulation = simulation,
        onDisable = if (comparisonOnly) null else onDisable,
        onClose = onClose
    )
}
