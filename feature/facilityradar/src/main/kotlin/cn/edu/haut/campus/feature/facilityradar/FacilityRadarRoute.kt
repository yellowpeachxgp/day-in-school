package cn.edu.haut.campus.feature.facilityradar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiEffect
import cn.edu.haut.campus.feature.facilityradar.ui.FacilityRadarScreen

/** 设施雷达装配边界：组合 owner、当前 Profile runtime、ViewModel 与一次性 Effect。 */
@Composable
fun FacilityRadarRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onNavigateToCloudLogin: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val sessionKey = facilityRadarSessionKey(activeSession.profileId, activeSession.generation)
    val viewModelStoreOwner = rememberFacilityRadarViewModelStoreOwner(sessionKey)
    val factory = remember(context, activeSession.profileId, activeSession.generation) {
        FacilityRadarViewModel.factory(
            repositoryFactory = {
                createCommunityFacilityRadarRepository(
                    context = context,
                    activeSession = activeSession,
                )
            },
        )
    }
    val viewModel: FacilityRadarViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory,
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                FacilityRadarUiEffect.NavigateBack -> onBack()
                FacilityRadarUiEffect.NavigateToCloudLogin -> onNavigateToCloudLogin()
            }
        }
    }

    FacilityRadarScreen(state = state, onAction = viewModel::dispatch)
}
