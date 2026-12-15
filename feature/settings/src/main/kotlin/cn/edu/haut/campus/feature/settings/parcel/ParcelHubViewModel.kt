package cn.edu.haut.campus.feature.settings.parcel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.XiaomiApiSimpleResult
import cn.edu.haut.campus.core.campusservices.XiaomiTrackPoint
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.ParcelPickupResult
import cn.edu.haut.campus.core.database.ParcelPickupUndo
import cn.edu.haut.campus.core.database.ParcelSyncResult
import cn.edu.haut.campus.core.database.ParcelSyncSource
import cn.edu.haut.campus.core.database.StationPickup
import cn.edu.haut.campus.core.database.refreshParcels
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiAction
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiState
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 快递聚合页状态 holder。 */
class ParcelHubViewModel(
    private val repository: CampusRepository,
    sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(repository, sessionStates), ParcelHubUiAction {
    private val mutableUiState = MutableStateFlow(ParcelHubUiState())
    val uiState: StateFlow<ParcelHubUiState> = mutableUiState.asStateFlow()

    init {
        launchSessionCollect(repository.parcelHubRepository.syncHistory) { value -> mutableUiState.update { it.copy(syncHistory = value) } }
        launchSessionCollect(repository.parcelHubRepository.pickupUndo) { value -> mutableUiState.update { it.copy(pickupUndo = value) } }
        launchSessionCollect(repository.parcelHubRepository.parcelItemsFlow) { value -> mutableUiState.update { it.copy(parcels = value) } }
        launchSessionCollect(repository.campusServicesRepository.installedExtensionPluginsFlow) { value -> mutableUiState.update { it.copy(plugins = value) } }
    }

    override suspend fun ensureDefaultReferencePluginsInstalled() = repository.campusServicesRepository.ensureDefaultReferencePluginsInstalled()
    override fun getXiaomiAccounts(): List<XiaomiAccountCredential> = repository.parcelHubRepository.getXiaomiAccounts()
    override suspend fun markParcelPickedUp(parcelId: String): ParcelPickupResult =
        if (isSessionValidForEmission()) repository.parcelHubRepository.markParcelPickedUp(parcelId)
        else ParcelPickupResult(0, 1)
    override suspend fun deleteParcelById(parcelId: String) = repository.parcelHubRepository.deleteParcelById(parcelId)
    override fun takePickupConfirmation(): StationPickup? =
        if (isSessionValidForEmission()) repository.parcelHubRepository.takePickupConfirmation() else null
    override suspend fun markAllStationParcelsPickedUp(selection: StationPickup): ParcelPickupResult =
        if (isSessionValidForEmission()) repository.parcelHubRepository.markAllStationParcelsPickedUp(selection)
        else ParcelPickupResult(0, selection.items.size)
    override suspend fun undoParcelPickup(receipt: ParcelPickupUndo): ParcelPickupResult =
        if (isSessionValidForEmission()) repository.parcelHubRepository.undoParcelPickup(receipt)
        else ParcelPickupResult(0, receipt.count)
    override suspend fun upsertParcelItemFromInput(
        trackingNumberRaw: String,
        carrierName: String,
        providerId: String,
        pickupCodeInput: String?,
        stationNameInput: String?,
        itemTitleInput: String?,
        rawNotificationText: String?
    ): Result<ParcelItemEntity> = repository.parcelHubRepository.upsertParcelItemFromInput(
        trackingNumberRaw, carrierName, providerId, pickupCodeInput, stationNameInput, itemTitleInput, rawNotificationText
    )
    override suspend fun saveXiaomiAccountFromWebLogin(
        token: String,
        cUserId: String,
        accountId: String,
        detectedPhones: List<String>
    ): Result<XiaomiAccountCredential> = repository.parcelHubRepository.saveXiaomiAccountFromWebLogin(token, cUserId, accountId, detectedPhones)
    override suspend fun removeXiaomiAccount(accountIdOrId: String) = repository.parcelHubRepository.removeXiaomiAccount(accountIdOrId)
    override suspend fun refreshParcelSource(source: ParcelSyncSource): ParcelSyncResult {
        if (!isSessionValidForEmission()) throw kotlinx.coroutines.CancellationException("快递所属档案已切换")
        return repository.refreshParcels(source).single()
    }
    override suspend fun sendXiaomiPhoneVerificationCode(accountIdOrId: String, phone: String): Result<XiaomiApiSimpleResult> =
        repository.parcelHubRepository.sendXiaomiPhoneVerificationCode(accountIdOrId, phone)
    override suspend fun verifyAndBindXiaomiPhone(accountIdOrId: String, phone: String, verificationCode: String): Result<XiaomiAccountCredential> =
        repository.parcelHubRepository.verifyAndBindXiaomiPhone(accountIdOrId, phone, verificationCode)
    override suspend fun addXiaomiPhoneDirectly(accountIdOrId: String, phone: String): Result<XiaomiAccountCredential> =
        repository.parcelHubRepository.addXiaomiPhoneDirectly(accountIdOrId, phone)
    override suspend fun unbindXiaomiPhone(accountIdOrId: String, phone: String): Result<XiaomiAccountCredential> =
        repository.parcelHubRepository.unbindXiaomiPhone(accountIdOrId, phone)
    override suspend fun fetchXiaomiParcelDetail(parcelId: String): Result<List<XiaomiTrackPoint>> =
        repository.parcelHubRepository.fetchXiaomiParcelDetail(parcelId)

    override fun resetStateForInvalidSession() {
        mutableUiState.value = ParcelHubUiState()
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ParcelHubViewModel(repository, sessionStates) }
        }
    }
}
