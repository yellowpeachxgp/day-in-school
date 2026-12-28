package cn.edu.haut.campus.feature.settings.root.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiAction
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiState
import cn.edu.haut.campus.feature.settings.state.SettingsPreferencesReader
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 隐私与数据分区状态 holder。 */
class SettingsDataViewModel(
    private val repository: CampusRepository
) : ViewModel(), SettingsDataUiAction {
    private val mutableUiState = MutableStateFlow(SettingsDataUiState(matrix = SettingsUiMatrix.Loading))
    val uiState: StateFlow<SettingsDataUiState> = mutableUiState.asStateFlow()

    internal val preferences = SettingsPreferencesReader(repository, viewModelScope) { matrix, prefs ->
        mutableUiState.update { it.copy(matrix = matrix, prefs = prefs ?: AppPreferencesState()) }
    }

    override suspend fun setCampusServiceFeatureFlag(
        utilitiesEnabled: Boolean?,
        libraryNativeEnabled: Boolean?,
        librarySeatEnabled: Boolean?,
        focusEnabled: Boolean?,
        showTodayFocusQuickPill: Boolean?,
        timetableInterchangeEnabled: Boolean?
    ) = repository.campusServicesRepository.setCampusServiceFeatureFlag(
        utilitiesEnabled,
        libraryNativeEnabled,
        librarySeatEnabled,
        focusEnabled,
        showTodayFocusQuickPill,
        timetableInterchangeEnabled
    )
    override suspend fun setAutoSyncEnabled(enabled: Boolean) = repository.syncOrchestrator.setAutoSyncEnabled(enabled)
    override suspend fun setGpaPrivacyShield(enabled: Boolean) = repository.gradesRepository.setGpaPrivacyShield(enabled)
    override suspend fun resetOnboardingForGuide() = repository.campusServicesRepository.resetOnboardingForGuide()
    override suspend fun wipeAllPersonalData() = repository.profileDataWiper.wipeAllPersonalData()

    companion object {
        fun factory(repository: CampusRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsDataViewModel(repository) }
        }
    }
}
