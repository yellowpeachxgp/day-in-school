package cn.edu.haut.campus.feature.settings.root.theme

import cn.edu.haut.campus.core.model.XiaxiaMix
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.WallpaperReadScope
import cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiAction
import cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiState
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 主题与外观分区状态 holder；只聚合偏好并委托分区写动作。 */
class SettingsThemeViewModel(
    private val repository: CampusRepository,
    sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(repository, sessionStates), SettingsThemeUiAction {
    private val mutableUiState = MutableStateFlow(SettingsThemeUiState())
    val uiState: StateFlow<SettingsThemeUiState> = mutableUiState.asStateFlow()

    init {
        launchSessionCollect(repository.campusServicesRepository.preferencesFlow) { prefs ->
            mutableUiState.update { it.copy(prefs = prefs, preferencesLoaded = true) }
        }
    }

    override suspend fun setXiaxiaMix(mix: XiaxiaMix) {
        check(isSessionValidForEmission()) { "账号已切换，请在当前账号重新操作" }
        val token = repository.campusServicesRepository.captureXiaxiaMixWriteToken()
        repository.campusServicesRepository.setXiaxiaMix(mix, token)
    }
    override suspend fun setThemeMode(mode: String) = repository.campusServicesRepository.setThemeMode(mode)
    override suspend fun setUiDesignStyle(styleKey: String) = repository.campusServicesRepository.setUiDesignStyle(styleKey)
    override suspend fun applyCuratedThemePreset(designStyleKey: String, paletteKey: String, clearWallpaper: Boolean) =
        repository.campusServicesRepository.applyCuratedThemePreset(designStyleKey, paletteKey, clearWallpaper)
    override suspend fun setUseDynamicColor(enabled: Boolean) = repository.campusServicesRepository.setUseDynamicColor(enabled)
    override suspend fun setThemePalette(paletteKey: String, customSeedArgb: Long?) =
        repository.campusServicesRepository.setThemePalette(paletteKey, customSeedArgb)
    override fun captureWallpaperRead() = WallpaperReadScope.capture(repository)
    override suspend fun applyWallpaperRead(
        read: WallpaperReadScope,
        localPath: String?,
        primarySeedArgb: Long,
        extractedSwatches: List<Long>,
        enableLiquidGlass: Boolean
    ) = read.commit(repository, localPath, primarySeedArgb, extractedSwatches, enableLiquidGlass)
    override suspend fun updateWallpaperVisualParams(alpha: Float?, blurDp: Float?, cardAlpha: Float?) =
        repository.campusServicesRepository.updateWallpaperVisualParams(alpha, blurDp, cardAlpha)
    override suspend fun resetWallpaperVisualParams() = repository.campusServicesRepository.resetWallpaperVisualParams()
    override suspend fun clearCustomWallpaperTheme() = repository.campusServicesRepository.clearCustomWallpaperTheme()
    override suspend fun updateHomeCardLayout(order: List<String>, hidden: Set<String>, fullWidth: Set<String>) =
        repository.campusServicesRepository.updateHomeCardLayout(order, hidden, fullWidth)
    override suspend fun resetHomeCardLayout() = repository.campusServicesRepository.resetHomeCardLayout()

    override fun resetStateForInvalidSession() {
        mutableUiState.value = SettingsThemeUiState()
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsThemeViewModel(repository, sessionStates) }
        }
    }
}
