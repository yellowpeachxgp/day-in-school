package cn.edu.haut.campus.feature.selectionsandbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionDraftStore
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxInput
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenario
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioStore
import cn.edu.haut.campus.core.solver.BranchAndBoundTimetableSolver
import cn.edu.haut.campus.core.solver.TimetableSolver
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiEffect
import cn.edu.haut.campus.feature.selectionsandbox.ui.CourseSandboxScreen
import java.time.Instant

internal class CourseSandboxViewModelFactory(
    private val contextProvider: suspend () -> CourseSandboxPageData,
    private val scenarioStore: CourseSandboxScenarioStore,
    private val exportDraft: suspend (CourseSandboxScenario) -> SelectionDraft,
    private val solver: TimetableSolver?,
    private val nowProvider: () -> Instant,
    private val saveCandidates: (suspend (String, String) -> Unit)?
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CourseSandboxViewModel::class.java))
        return CourseSandboxViewModel(
            contextProvider,
            scenarioStore,
            exportDraft,
            solver ?: BranchAndBoundTimetableSolver.create(),
            nowProvider,
            saveCandidates
        ) as T
    }
}

/** 宿主传入当前账号会话和已有只读目录快照。页面退出或世代变化会释放旧会话资源。 */
@Composable
fun CourseSandboxRoute(
    coordinator: AccountSessionCoordinator,
    session: ActiveSession,
    onBack: () -> Unit,
    catalogs: CourseSandboxCatalogSource = CourseSandboxCatalogSource.Unavailable,
    nowProvider: () -> Instant = Instant::now
) {
    val runtime = remember(coordinator, session, catalogs, nowProvider) {
        ScopedCourseSandboxRuntime(coordinator, session, catalogs, nowProvider)
    }
    key(runtime) {
        val contextProvider = remember(runtime) { runtime::loadPage }
        val exportDraft = remember(runtime) { runtime::export }
        val saveCandidates = remember(runtime) { runtime::saveCandidates }
        CourseSandboxRouteContent(
            contextProvider,
            runtime,
            exportDraft,
            courseSandboxSessionKey(session.profileId, session.generation),
            onBack,
            null,
            nowProvider,
            saveCandidates
        )
    }
}

/** 显式端口装配入口，保持现有预览、测试与宿主调用语义。 */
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
    val exportDraft = remember(draftStore) { legacyDraftExporter(draftStore) }
    val pageProvider: suspend () -> CourseSandboxPageData = remember(contextProvider) {
        { CourseSandboxPageData(contextProvider()) }
    }
    CourseSandboxRouteContent(
        pageProvider,
        scenarioStore,
        exportDraft,
        courseSandboxSessionKey(profileId, sessionGeneration),
        onBack,
        solver,
        nowProvider
    )
}

@Composable
private fun CourseSandboxRouteContent(
    contextProvider: suspend () -> CourseSandboxPageData,
    scenarioStore: CourseSandboxScenarioStore,
    exportDraft: suspend (CourseSandboxScenario) -> SelectionDraft,
    sessionKey: String,
    onBack: () -> Unit,
    solver: TimetableSolver?,
    nowProvider: () -> Instant,
    saveCandidates: (suspend (String, String) -> Unit)? = null
) {
    val viewModelStoreOwner = rememberCourseSandboxViewModelStoreOwner(sessionKey)
    val factory = remember(contextProvider, scenarioStore, exportDraft, solver, nowProvider, saveCandidates) {
        CourseSandboxViewModelFactory(contextProvider, scenarioStore, exportDraft, solver, nowProvider, saveCandidates)
    }
    val viewModel: CourseSandboxViewModel = viewModel(viewModelStoreOwner = viewModelStoreOwner, key = sessionKey, factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back by rememberUpdatedState(onBack)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                CourseSandboxUiEffect.NavigateBack -> back()
            }
        }
    }

    CourseSandboxScreen(state = state, onAction = viewModel::onAction)
}
