package cn.edu.haut.campus.feature.facilityradar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.contentPackIdentityEpoch
import cn.edu.haut.campus.core.reminder.ReminderPermissions
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMapTarget
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiEffect
import cn.edu.haut.campus.feature.facilityradar.ui.FacilityRadarScreen
import java.time.Clock

/** 设施雷达装配边界：组合 owner、当前 Profile runtime、ViewModel 与一次性 Effect。 */
@Composable
fun FacilityRadarRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onNavigateToCloudLogin: () -> Unit,
    onNavigateToMap: ((FacilityMapTarget) -> Unit)? = null,
) {
    val context = LocalContext.current.applicationContext
    val epochs = remember(activeSession) { activeSession.repository.contentPackIdentityEpoch }
    val identityEpoch by epochs.collectAsStateWithLifecycle(initialValue = -1L)
    if (identityEpoch < 0L) return
    val sessionKey = facilityRadarSessionKey(activeSession.profileId, activeSession.generation) + ":" + identityEpoch
    val repositoryFactory = remember(context, sessionKey) {
        suspend { createCommunityFacilityRadarRepository(context, activeSession) }
    }
    FacilityRadarRoute(
        sessionKey = sessionKey,
        repositoryFactory = repositoryFactory,
        onBack = onBack,
        onNavigateToCloudLogin = onNavigateToCloudLogin,
        onNavigateToMap = onNavigateToMap,
        onOpenNotificationSettings = { context.startActivity(ReminderPermissions.buildNotificationSettingsIntent(context)) },
    )
}

@Composable
internal fun FacilityRadarRoute(
    sessionKey: String,
    repositoryFactory: suspend () -> FacilityRadarRepository,
    onBack: () -> Unit,
    onNavigateToCloudLogin: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    clock: Clock = Clock.systemUTC(),
    onNavigateToMap: ((FacilityMapTarget) -> Unit)? = null,
) {
    val viewModelStoreOwner = rememberFacilityRadarViewModelStoreOwner(sessionKey)
    val factory = remember(repositoryFactory, clock) { FacilityRadarViewModel.factory(repositoryFactory, clock) }
    val viewModel: FacilityRadarViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory,
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.dispatch(FacilityRadarUiAction.TimersResumed)
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                FacilityRadarUiEffect.NavigateBack -> onBack()
                FacilityRadarUiEffect.NavigateToCloudLogin -> onNavigateToCloudLogin()
                FacilityRadarUiEffect.OpenTimerNotificationSettings -> onOpenNotificationSettings()
            }
        }
    }

    FacilityRadarScreen(state = state, onAction = viewModel::dispatch, onNavigateToMap = onNavigateToMap)
}
