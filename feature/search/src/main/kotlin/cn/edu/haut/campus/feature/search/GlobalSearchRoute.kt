package cn.edu.haut.campus.feature.search

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.vault.VaultCourseMaterialReader
import cn.edu.haut.campus.feature.search.state.GlobalSearchInputs
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import cn.edu.haut.campus.feature.search.ui.GlobalSearchScreen

/** 原件显示期间即使结果列表刷新，仍用点击时的查询在原页定位。 */
private data class OpenMaterial(
    val target: GlobalSearchUiEffect.NavigateToKnowledge,
    val query: String
)

/** 全局搜索装配边界：组合 owner、当前 Profile 的 Vault 只读 runtime、ViewModel 与一次性导航 Effect。 */
@Composable
fun GlobalSearchRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onNavigateToTimetable: (String) -> Unit,
    onNavigateToGrades: () -> Unit,
    onNavigateToToday: () -> Unit,
    onNavigateToKnowledge: ((materialId: String, pageIndex: Int?) -> Unit)? = null,
    initialInputs: GlobalSearchInputs = GlobalSearchInputs(),
    hideGradeScores: Boolean = false,
    onLeaveForHost: (GlobalSearchInputs) -> Unit = {},
    courseSpace: (@Composable (courseId: String, termId: String?, back: () -> Unit) -> Unit)? = null,
    original: (@Composable (target: GlobalSearchUiEffect.NavigateToKnowledge, query: String, back: () -> Unit) -> Unit)? = null,
) = key(AccountSessionState.Ready(activeSession)) {
    val sessionKey = globalSearchSessionKey(activeSession.profileId, activeSession.generation)
    val viewModelStoreOwner = rememberGlobalSearchViewModelStoreOwner(sessionKey)
    val factory = remember(sessionKey) {
        GlobalSearchViewModel.factory(
            runtime = createVaultGlobalSearchRuntime(activeSession, knowledgeNavigationAvailable = true),
            initialInputs = initialInputs,
            hideGradeScores = hideGradeScores,
        )
    }
    val viewModel: GlobalSearchViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory,
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var material by remember(sessionKey) { mutableStateOf<OpenMaterial?>(null) }
    var course by remember(sessionKey) { mutableStateOf<GlobalSearchUiEffect.NavigateToTimetable?>(null) }
    val hasCourseSpace by rememberUpdatedState(courseSpace != null)
    val hasOriginal by rememberUpdatedState(original != null)
    val back by rememberUpdatedState(onBack)
    val timetable by rememberUpdatedState(onNavigateToTimetable)
    val grades by rememberUpdatedState(onNavigateToGrades)
    val today by rememberUpdatedState(onNavigateToToday)
    val openKnowledge by rememberUpdatedState(onNavigateToKnowledge)
    val saveInputs by rememberUpdatedState(onLeaveForHost)

    LaunchedEffect(viewModel, hideGradeScores) { viewModel.setGradePrivacyEnabled(hideGradeScores) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is GlobalSearchUiEffect.ResultNavigation &&
                !viewModel.isCurrentSearchGeneration(effect.searchGeneration)
            ) return@collect
            when (effect) {
                GlobalSearchUiEffect.NavigateBack -> back()
                is GlobalSearchUiEffect.NavigateToTimetable -> {
                    if (hasCourseSpace && effect.isCourse) {
                        viewModel.dispatch(GlobalSearchUiAction.HistoryDismissed)
                        course = effect
                    } else {
                        saveInputs(viewModel.uiState.value.inputs())
                        timetable(effect.courseId)
                    }
                }
                is GlobalSearchUiEffect.NavigateToGrades -> {
                    saveInputs(viewModel.uiState.value.inputs())
                    grades()
                }
                is GlobalSearchUiEffect.NavigateToToday -> {
                    saveInputs(viewModel.uiState.value.inputs())
                    today()
                }
                is GlobalSearchUiEffect.NavigateToKnowledge -> {
                    val host = openKnowledge
                    if (host != null && !hasOriginal) {
                        saveInputs(viewModel.uiState.value.inputs())
                        host(effect.materialId, effect.pageIndex)
                    } else {
                        viewModel.dispatch(GlobalSearchUiAction.HistoryDismissed)
                        material = OpenMaterial(effect, viewModel.uiState.value.query)
                    }
                }
            }
        }
    }

    // 搜索结果切到课程页时暂时离开组合，返回后恢复原来的滚动位置。
    val listState = rememberLazyListState()
    val opened = material
    val target = opened?.target
    val selected = course
    if (selected != null && courseSpace != null) {
        courseSpace(selected.courseId, selected.termId) { course = null }
    } else if (target != null && original == null) {
        key(sessionKey, target) {
            val reader = remember {
                val repository = activeSession.repository
                VaultCourseMaterialReader(repository.currentAccountDatabase, repository.currentAccountScope)
            }
            SearchMaterialRoute(target, reader::preview, onBack = { material = null })
        }
    } else {
        // 偏好 Flow 更新后，即使 ViewModel 尚未收到事件，也不绘制旧成绩或历史快照。
        val visible = if (state.hideGradeScores == hideGradeScores) state else state.copy(
            status = GlobalSearchStatus.LOADING,
            results = emptyList(),
            totalCount = 0,
            nextOffset = null,
            history = null,
            deletedHistory = null,
            notice = null,
            errorMessage = null,
        )
        GlobalSearchScreen(
            state = visible,
            onAction = viewModel::dispatch,
            courseSpaceAvailable = courseSpace != null,
            listState = listState
        )
        if (opened != null && original != null) {
            original(opened.target, opened.query) { material = null }
        }
    }
}
