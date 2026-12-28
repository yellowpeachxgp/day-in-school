package cn.edu.haut.campus.feature.settings.root.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.feature.settings.root.network.state.SettingsNetworkUiAction
import cn.edu.haut.campus.feature.settings.root.network.state.SettingsNetworkUiEffect
import cn.edu.haut.campus.feature.settings.root.ui.NetworkProxyAndCloudConfigSection
import cn.edu.haut.campus.feature.settings.state.showStatus

/** 设置根页「网络与更新线路」分区 Route。 */
@Composable
fun SettingsNetworkRouteSection(
    repository: CampusRepository,
    onFeedback: (String) -> Unit,
    viewModelStoreOwner: ViewModelStoreOwner
) {
    val viewModel: SettingsNetworkViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = "settings-network-" + repository.profileId + "-" + repository.sessionGeneration,
        factory = SettingsNetworkViewModel.factory(repository)
    )
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    if (viewModel.preferences.showStatus(state.matrix, "网络")) return
    LaunchedEffect(viewModel, onFeedback) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsNetworkUiEffect.ShowFeedback -> onFeedback(effect.message)
            }
        }
    }
    NetworkProxyAndCloudConfigSection(
        proxyConfig = state.prefs.networkProxyConfig,
        onSaveProxyConfig = {
            if (viewModel.preferences.accepts(state.matrix)) viewModel.onAction(SettingsNetworkUiAction.SaveProxyConfig(it))
        },
        onResetProxyConfig = {
            if (viewModel.preferences.accepts(state.matrix)) viewModel.onAction(SettingsNetworkUiAction.ResetProxyConfig)
        }
    )
}
