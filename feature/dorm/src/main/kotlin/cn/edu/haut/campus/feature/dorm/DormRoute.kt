package cn.edu.haut.campus.feature.dorm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Clock
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState
import cn.edu.haut.campus.feature.dorm.ui.DormGroupControls
import cn.edu.haut.campus.feature.dorm.ui.DormScreen
import cn.edu.haut.campus.feature.dorm.ui.DormRotationControls
import cn.edu.haut.campus.feature.dorm.ui.DormPrivatePanel

/** 宿舍协作骨架 Route：组合作用域内装配 client/VM；身份世代变化时整棵树重建。 */
@Composable
fun DormRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onOpenElectricity: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val repository = activeSession.repository
    val lifecycle = LocalLifecycleOwner.current
    val identityKey by remember(repository) {
        repository.cloudIdentityRepository.cloudIdentityBindingFlow.map { binding ->
            binding?.let { it.cloudUserId to it.linkedAtEpochMillis } ?: ("" to 0L)
        }
    }.collectAsStateWithLifecycle(initialValue = null)
    val sessionKey = dormSessionKey(activeSession.profileId, activeSession.generation)
    val prefs by repository.campusServicesRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
    if (identityKey == null || prefs == null) {
        DormScreen(state = DormUiState(), onAction = { if (it == DormUiAction.Back) onBack() })
        return
    }
    val cloudBaseKey = NetworkProxyConfig.normalizeCloudApiBaseUrl(prefs?.networkProxyConfig?.customCloudApiBaseUrl)
    val viewModelStoreOwner = key(activeSession, cloudBaseKey, identityKey) { rememberDormViewModelStoreOwner(sessionKey) }
    val runtimeResult by key(activeSession, cloudBaseKey, identityKey) {
        produceState<Result<DormCollaborationRuntime>?>(initialValue = null) {
            value = runCatching {
                DormCollaborationAssembly.create(
                    repository = repository,
                    filesDir = context.filesDir,
                )
            }
        }
    }

    val result = runtimeResult
    if (result == null) {
        DormScreen(
            state = DormUiState(status = DormScreenStatus.LOADING, loading = true),
            onAction = { action -> if (action == DormUiAction.Back) onBack() },
        )
    } else if (result.isSuccess) {
        val runtime = result.getOrThrow()
        val viewModel: DormViewModel = viewModel(
            viewModelStoreOwner = viewModelStoreOwner,
            key = sessionKey,
            factory = DormViewModel.factory(
                port = runtime.collaborationPort,
                utilityStatusPort = runtime.utilityStatusPort,
                schoolId = activeSession.school.id.value,
                currentCloudUserId = runtime.currentCloudUserId,
                initialGroupId = runtime.initialGroupId,
                ledgerJournal = { user, group ->
                    DormPrivateStore(context, activeSession, runtime, checkNotNull(user), group, null).ledgerJournal()
                },
                clock = Clock.system(repository.timeZone),
            ),
        )
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        DormScreen(
            state = state.copy(loginAvailable = true, zone = repository.timeZone),
            onAction = { action ->
                when (action) {
                    DormUiAction.Back -> onBack()
                    DormUiAction.OpenElectricity -> onOpenElectricity()
                    DormUiAction.OpenLogin -> DormLoginReturn.open(
                        context, lifecycle, activeSession, viewModel.requestedGroupId,
                        onFailure = { viewModel.dispatch(DormUiAction.Refresh) },
                    )
                    else -> viewModel.dispatch(action)
                }
            },
            privateControls = {
                if (state.snapshot?.staleness == cn.edu.haut.campus.core.model.Staleness.FRESH) {
                    DormPrivatePanel(activeSession, runtime, state, viewModel::onCollaborationChanged)
                }
            },
            rotationControls = { enabled ->
                state.snapshot?.let { snapshot ->
                    if (snapshot.staleness == cn.edu.haut.campus.core.model.Staleness.FRESH) {
                        key(runtime, snapshot.selectedGroupId) {
                            DormRotationControls(snapshot, runtime, enabled, viewModel::onCollaborationChanged)
                        }
                    }
                }
            },
            groupControls = {
                runtime.groupMembership?.let { port ->
                    DormGroupControls(
                        port = port,
                        groupId = state.snapshot?.selectedGroupId,
                        enabled = !state.loading && !state.actionInFlight,
                        onJoined = viewModel::onGroupJoined,
                        onLeft = viewModel::onGroupLeft,
                        onRosterChanged = viewModel::onGroupRosterChanged,
                        onLoginRequired = viewModel::onLoginRequired,
                        inviteZone = repository.timeZone,
                    )
                }
            },
        )
    } else {
        DormScreen(
            state = DormUiState(
                loading = false,
                status = DormScreenStatus.ERROR_NON_RETRYABLE,
                statusDetail = "暂时无法打开宿舍协作，请重新进入页面。",
            ),
            onAction = { action -> if (action == DormUiAction.Back) onBack() },
        )
    }
}
