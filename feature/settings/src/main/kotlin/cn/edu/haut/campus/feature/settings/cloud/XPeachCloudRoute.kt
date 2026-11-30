package cn.edu.haut.campus.feature.settings.cloud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.ExtensionPluginRuntimeRegistry
import cn.edu.haut.campus.feature.settings.plugin.PluginManagementViewModel
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiState
import cn.edu.haut.campus.feature.settings.cloud.ui.NativeCloudLogin
import cn.edu.haut.campus.feature.settings.cloud.ui.nativeCloudLogin
import cn.edu.haut.campus.feature.settings.cloud.ui.XPeachCloudAccountScreenContent
import cn.edu.haut.campus.feature.settings.state.rememberSettingsSessionViewModelStoreOwner
import cn.edu.haut.campus.feature.settings.state.settingsSessionKey

/** 云账号 Route：只装配状态与纯渲染 UI。 */
@Composable
fun XPeachCloudRoute(
    repository: CampusRepository,
    onBack: () -> Unit,
    onNavigateToCloudSeatBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionStates = remember(context) { AccountSessionCoordinator.getInstance(context).states }
    val sessionState by sessionStates.collectAsStateWithLifecycle()
    val sessionKey = "xpeach-cloud-" + settingsSessionKey(repository.profileId, repository.sessionGeneration)
    val viewModelStoreOwner = rememberSettingsSessionViewModelStoreOwner(sessionKey)
    val viewModel: XPeachCloudViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = XPeachCloudViewModel.factory(repository, sessionStates)
    )
    val extensionInstaller = remember(context, repository.profileId) {
        ExtensionPluginRuntimeRegistry.installerForContext(context, repository.profileId)
    }
    val pluginViewModel: PluginManagementViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = "plugin-management-" + sessionKey,
        factory = PluginManagementViewModel.factory(
            profileId = repository.profileId,
            schoolId = repository.schoolId,
            sessionGeneration = repository.sessionGeneration,
            isSessionActive = { repository.isSessionActive },
            installer = extensionInstaller,
            sessionStates = sessionStates
        )
    )
    val pluginManagementState by pluginViewModel.uiState.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentCloudGeneration by repository.libraryBookingPlanRepository.publishedLibrarySeatCloudGeneration.collectAsStateWithLifecycle()
    val active = (sessionState as? AccountSessionState.Ready)?.active
    XPeachCloudRouteContent(
        state = state,
        actions = viewModel,
        profileGeneration = repository.sessionGeneration.takeIf {
            active != null && active.repository === repository && active.generation == it
        },
        cloudGeneration = currentCloudGeneration,
        onBack = onBack,
        onNavigateToCloudSeatBooking = onNavigateToCloudSeatBooking,
        pluginManagementState = pluginManagementState,
        onPluginManagementAction = pluginViewModel::onAction
    )
}

@Composable
internal fun XPeachCloudRouteContent(
    state: XPeachCloudUiState,
    actions: XPeachCloudUiAction,
    profileGeneration: Long?,
    cloudGeneration: Long?,
    onBack: () -> Unit,
    onNavigateToCloudSeatBooking: () -> Unit = {},
    pluginManagementState: PluginManagementUiState = PluginManagementUiState(),
    onPluginManagementAction: (PluginManagementUiAction) -> Unit = {},
    login: NativeCloudLogin = nativeCloudLogin
) {
    if (profileGeneration == null) return
    val visible = state.accountBookings?.takeIf {
        it.profileId == actions.profileId && it.profileGeneration == profileGeneration &&
            it.cloudGeneration == cloudGeneration
    }
    key(actions.profileId, profileGeneration) {
        XPeachCloudAccountScreenContent(
            state = state.copy(accountBookings = visible),
            actions = actions,
            profileGeneration = profileGeneration,
            cloudGeneration = cloudGeneration,
            onBack = onBack,
            onNavigateToCloudSeatBooking = onNavigateToCloudSeatBooking,
            pluginManagementState = pluginManagementState,
            onPluginManagementAction = onPluginManagementAction,
            login = login
        )
    }
}
