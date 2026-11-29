package cn.edu.haut.campus.feature.selectionsandbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.selection.SelectionDraftStore
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxInput
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioStore
import cn.edu.haut.campus.core.solver.TimetableSolver
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiEffect
import cn.edu.haut.campus.feature.selectionsandbox.ui.CourseSandboxScreen
import java.time.Instant

internal class CourseSandboxViewModelFactory(
    private val contextProvider: suspend () -> CourseSandboxInput,
    private val scenarioStore: CourseSandboxScenarioStore,
    private val draftStore: SelectionDraftStore,
    private val solver: TimetableSolver?,
    private val nowProvider: () -> Instant
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CourseSandboxViewModel::class.java))
        return if (solver == null) {
            CourseSandboxViewModel(contextProvider, scenarioStore, draftStore, nowProvider = nowProvider)
        } else {
            CourseSandboxViewModel(contextProvider, scenarioStore, draftStore, solver, nowProvider)
        } as T
    }
}

/** 选课沙盘装配边界：组合 owner、显式上下文/存储 Port、会话 ViewModel 与一次性 Effect。 */
@Composable
fun CourseSandboxRoute(
    contextProvider: suspend () -> CourseSandboxInput,
    scenarioStore: CourseSandboxScenarioStore,
    draftStore: SelectionDraftStore,
    profileId: String,
    sessionGeneration: Long?,
    onBack: () -> Unit,
    solver: TimetableSolver? = null,
    nowProvider: () -> Instant = Instant::now
) {
    val sessionKey = courseSandboxSessionKey(profileId, sessionGeneration)
    val viewModelStoreOwner = rememberCourseSandboxViewModelStoreOwner(sessionKey)
    val factory = remember(contextProvider, scenarioStore, draftStore, solver, nowProvider) {
        CourseSandboxViewModelFactory(contextProvider, scenarioStore, draftStore, solver, nowProvider)
    }
    val viewModel: CourseSandboxViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                CourseSandboxUiEffect.NavigateBack -> onBack()
            }
        }
    }

    CourseSandboxScreen(state = state, onAction = viewModel::onAction)
}
