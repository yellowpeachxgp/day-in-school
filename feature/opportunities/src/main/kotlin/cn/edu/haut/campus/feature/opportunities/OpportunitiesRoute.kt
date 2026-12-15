package cn.edu.haut.campus.feature.opportunities

import androidx.compose.runtime.LaunchedEffect
import cn.edu.haut.campus.core.guide.android.GuideWebActions
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunityLinkEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.guide.android.GuideAndroidRuntimeRegistry
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.ui.OpportunitiesScreen
import java.math.BigDecimal
import kotlinx.coroutines.flow.map

/** 机会中心装配边界：同一账号 runtime、成绩输入、ViewModel 与骨架 UI。 */
@Composable
fun OpportunitiesRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val repository = activeSession.repository
    if (activeSession.school.id != SchoolDirectory.HAUT_SCHOOL_ID) {
        OpportunitiesScreen(
            state = OpportunitiesUiState(
                status = OpportunitiesStatus.ERROR,
                errorMessage = "暂未收录这所学校的机会信息。"
            ),
            onAction = {},
            onBack = onBack
        )
        return
    }
    val sessionKey = opportunitiesSessionKey(activeSession.profileId, activeSession.generation)
    val viewModelStoreOwner = rememberOpportunitiesViewModelStoreOwner(sessionKey)
    val guideRuntime = remember(context, activeSession.profileId, activeSession.generation) {
        GuideAndroidRuntimeRegistry.hautGuide(
            context = context,
            database = repository.currentAccountDatabase,
            zone = repository.timeZone
        )
    }
    val officialGpaFlow = remember(repository) {
        repository.campusServicesRepository.preferencesFlow.map { prefs ->
            prefs.officialGpaValuePlain?.let { raw ->
                runCatching { BigDecimal(raw) }.getOrNull()
            }
        }
    }
    val factory = remember(context, activeSession.profileId, activeSession.generation) {
        OpportunitiesViewModel.factory(
            accountScope = repository.currentAccountScope,
            guidePackage = guideRuntime.opportunityResult.getOrNull(),
            tracker = guideRuntime.opportunityTracker,
            progressStore = guideRuntime.progressStore,
            gradeAttemptsFlow = repository.gradesRepository.gradeAttemptsFlow,
            officialGpaFlow = officialGpaFlow,
            clock = java.time.Clock.system(repository.timeZone)
        )
    }
    val viewModel: OpportunitiesViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory
    )
    LaunchedEffect(viewModel, context) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is OpportunityLinkEffect.Open -> if (!GuideWebActions.open(context, effect.url)) {
                    viewModel.onAction(OpportunitiesUiAction.LinkOpenFailed(effect.itemId, effect.url))
                }
                is OpportunityLinkEffect.Copy -> {
                    val copied = GuideWebActions.copy(context, effect.label, effect.text)
                    viewModel.onAction(OpportunitiesUiAction.CopyResult(copied))
                }
            }
        }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OpportunitiesScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack
    )
}
