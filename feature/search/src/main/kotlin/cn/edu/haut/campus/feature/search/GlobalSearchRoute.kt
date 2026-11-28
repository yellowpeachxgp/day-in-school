package cn.edu.haut.campus.feature.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import cn.edu.haut.campus.feature.search.ui.GlobalSearchScreen

/** 全局搜索装配边界：组合 owner、当前 Profile 的 Vault 只读 runtime、ViewModel 与一次性导航 Effect。 */
@Composable
fun GlobalSearchRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onNavigateToTimetable: (String) -> Unit,
    onNavigateToGrades: () -> Unit,
    onNavigateToToday: () -> Unit,
    onNavigateToKnowledge: ((materialId: String, pageIndex: Int?) -> Unit)? = null,
) {
    val sessionKey = globalSearchSessionKey(activeSession.profileId, activeSession.generation)
    val viewModelStoreOwner = rememberGlobalSearchViewModelStoreOwner(sessionKey)
    val factory = remember(activeSession.profileId, activeSession.generation, onNavigateToKnowledge != null) {
        GlobalSearchViewModel.factory(
            createVaultGlobalSearchRuntime(
                activeSession = activeSession,
                knowledgeNavigationAvailable = onNavigateToKnowledge != null,
            )
        )
    }
    val viewModel: GlobalSearchViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory,
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                GlobalSearchUiEffect.NavigateBack -> onBack()
                is GlobalSearchUiEffect.NavigateToTimetable -> onNavigateToTimetable(effect.courseId)
                GlobalSearchUiEffect.NavigateToGrades -> onNavigateToGrades()
                GlobalSearchUiEffect.NavigateToToday -> onNavigateToToday()
                is GlobalSearchUiEffect.NavigateToKnowledge -> onNavigateToKnowledge?.invoke(effect.materialId, effect.pageIndex)
            }
        }
    }

    GlobalSearchScreen(state = state, onAction = viewModel::dispatch)
}
