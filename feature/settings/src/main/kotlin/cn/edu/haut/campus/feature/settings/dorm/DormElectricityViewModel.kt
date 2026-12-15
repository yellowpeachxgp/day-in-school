package cn.edu.haut.campus.feature.settings.dorm

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.campusservices.OnlineUtilityRoomSnapshot
import cn.edu.haut.campus.core.campusservices.UtilityAccountReadResult
import cn.edu.haut.campus.core.campusservices.WanxiaoUtilityClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiAction
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiState
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 宿舍水电状态 holder：聚合水电 Flow，并把拆分前 Repository 写动作委托在 ViewModel 内。 */
class DormElectricityViewModel(
    private val repository: CampusRepository,
    sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(repository, sessionStates), DormElectricityUiAction {
    private val mutableUiState = MutableStateFlow(DormElectricityUiState(prefs = AppPreferencesState(utilitiesEnabled = false)))
    val uiState: StateFlow<DormElectricityUiState> = mutableUiState.asStateFlow()

    init {
        launchSessionCollect(repository.campusServicesRepository.preferencesFlow) { value -> mutableUiState.update { it.copy(prefs = value) } }
        launchSessionCollect(repository.campusServicesRepository.utilityOnlineRoomsFlow) { value -> mutableUiState.update { it.copy(onlineRooms = value) } }
        launchSessionCollect(repository.campusServicesRepository.utilityDailySamplesFlow) { value -> mutableUiState.update { it.copy(dailySamples = value) } }
        launchSessionCollect(repository.campusServicesRepository.utilityMetersFlow) { value -> mutableUiState.update { it.copy(meters = value) } }
        launchSessionCollect(repository.campusServicesRepository.utilityReadingsFlow) { value -> mutableUiState.update { it.copy(readings = value) } }
    }

    override fun readUtilityAccountResult(): UtilityAccountReadResult = repository.campusServicesRepository.readUtilityAccountResult()

    override suspend fun updateUtilityNotificationConfig(enabled: Boolean?, dailyHour: Int?, lowBalanceThreshold: Float?) =
        repository.campusServicesRepository.updateUtilityNotificationConfig(enabled, dailyHour, lowBalanceThreshold)

    override suspend fun sendTestUtilityNotification(nowEpochMs: Long): Boolean =
        repository.campusServicesRepository.sendTestUtilityNotification(nowEpochMs)

    override suspend fun clearUtilityAccountAndOnlineCache() = repository.campusServicesRepository.clearUtilityAccountAndOnlineCache()

    override suspend fun queryOnce(input: String?): Result<List<OnlineUtilityRoomSnapshot>> = runCatching {
        val wipe = repository.profileDataWiper.wipeState.value
        fun checkOwner() {
            check(isSessionValidForEmission() && wipe.allowsAccess && repository.profileDataWiper.wipeState.value == wipe)
        }
        checkOwner()
        val preferences = repository.campusServicesRepository.preferencesFlow
        check(preferences.first().utilitiesEnabled)
        val account = input ?: (readUtilityAccountResult() as? UtilityAccountReadResult.Active)?.plainAccount
        val rooms = WanxiaoUtilityClient().queryOwnBoundRooms(account.orEmpty(), allowUnverifiedTransport = true)
        check(preferences.first().utilitiesEnabled)
        checkOwner()
        rooms
    }.onFailure { if (it is CancellationException) throw it }

    override suspend fun saveAndRefreshOnlineUtilities(rawAccount: String?, allowUnverified: Boolean): Result<List<OnlineUtilityRoomSnapshot>> =
        repository.campusServicesRepository.saveAndRefreshOnlineUtilities(rawAccount, allowUnverified)

    override suspend fun updateOnlineRoomCampus(roomId: String, campusCode: String?) =
        repository.campusServicesRepository.updateOnlineRoomCampus(roomId, campusCode)

    override suspend fun deleteUtilityMeter(meterId: String) = repository.campusServicesRepository.deleteUtilityMeter(meterId)

    override suspend fun deleteUtilityReading(readingId: String) = repository.campusServicesRepository.deleteUtilityReading(readingId)

    override suspend fun saveUtilityMeter(name: String, campusName: String, roomName: String, unit: String, lowThreshold: Double) =
        repository.campusServicesRepository.saveUtilityMeter(name, campusName, roomName, unit, lowThreshold)

    override suspend fun addUtilityReading(meterId: String, value: Double, topUpValue: Double, note: String) =
        repository.campusServicesRepository.addUtilityReading(meterId, value, topUpValue, note)

    override fun resetStateForInvalidSession() {
        mutableUiState.value = DormElectricityUiState(prefs = AppPreferencesState(utilitiesEnabled = false))
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { DormElectricityViewModel(repository, sessionStates) }
        }
    }
}
