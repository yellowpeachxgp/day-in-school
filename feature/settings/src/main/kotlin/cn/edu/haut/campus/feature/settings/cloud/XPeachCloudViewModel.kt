package cn.edu.haut.campus.feature.settings.cloud

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.core.database.CloudUnlinkConfirmation
import cn.edu.haut.campus.core.database.InstalledExtensionPluginEntity
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiState
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update

/** 云账号页状态 holder：聚合云身份、预约计划与已安装扩展 Flow。 */
class XPeachCloudViewModel(
    private val repository: CampusRepository,
    sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(repository, sessionStates), XPeachCloudUiAction {
    private val mutableUiState = MutableStateFlow(XPeachCloudUiState())
    val uiState: StateFlow<XPeachCloudUiState> = mutableUiState.asStateFlow()

    init {
        val plans = repository.libraryBookingPlanRepository
        launchSessionJob {
            plans.cloudAccountBookingChanges.collect {
                plans.publishCloudAccountBookings { account ->
                    if (isSessionValidForEmission()) mutableUiState.update { it.copy(accountBookings = account) }
                }
            }
        }
        launchSessionCollect(repository.cloudIdentityRepository.cloudUnlinkNeedsVerification) { value ->
            mutableUiState.update { it.copy(cloudUnlinkNeedsVerification = value) }
        }
        launchSessionCollect(repository.campusServicesRepository.installedExtensionPluginsFlow) { value -> mutableUiState.update { it.copy(plugins = value) } }
    }

    override val profileId: String get() = repository.profileId
    override fun isCurrentProfileSession() = isSessionValidForEmission()
    override suspend fun ensureDefaultReferencePluginsInstalled() = repository.campusServicesRepository.ensureDefaultReferencePluginsInstalled()
    override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> = repository.syncOrchestrator.syncWithCampusCloud()
    override suspend fun refreshXpeachWalletBalance(): Double? = repository.cloudIdentityRepository.refreshXpeachWalletBalance()
    override suspend fun captureCloudLoginScope(): CloudLoginScope {
        if (!isCurrentProfileSession()) throw CloudLoginSupersededException()
        return repository.cloudIdentityRepository.captureCloudLoginScope()
    }

    override suspend fun saveVerifiedXpeachCloudAccount(
        profile: XpeachCloudAccountProfile, expected: CloudLoginScope
    ): CloudIdentityBindingEntity {
        if (!isCurrentProfileSession()) throw CloudLoginSupersededException()
        val saved = repository.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(profile, expected)
        if (!isCurrentProfileSession() ||
            repository.libraryBookingPlanRepository.publishedLibrarySeatCloudGeneration.value != expected.cloudGeneration + 1L
        ) throw CloudLoginSupersededException()
        return saved
    }
    override suspend fun prepareCloudUnlink(expectedCloudUserId: String) =
        repository.cloudIdentityRepository.prepareCloudUnlink(expectedCloudUserId)
    override suspend fun unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation: CloudUnlinkConfirmation) =
        repository.cloudIdentityRepository.unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation)
    override suspend fun verifyPendingCloudUnlink() = repository.cloudIdentityRepository.verifyPendingCloudUnlink()
    override suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult> =
        repository.syncOrchestrator.reconfirmAndRestoreCloudBookingPlans()
    override suspend fun upsertExtensionPlugin(entity: InstalledExtensionPluginEntity) =
        repository.campusServicesRepository.upsertExtensionPlugin(entity)
    override suspend fun removeExtensionPlugin(pluginId: String) = repository.campusServicesRepository.removeExtensionPlugin(pluginId)

    override fun resetStateForInvalidSession() {
        mutableUiState.value = XPeachCloudUiState()
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { XPeachCloudViewModel(repository, sessionStates) }
        }
    }
}
