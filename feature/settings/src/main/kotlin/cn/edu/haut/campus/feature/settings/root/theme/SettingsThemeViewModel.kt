package cn.edu.haut.campus.feature.settings.root.theme

import cn.edu.haut.campus.core.model.XiaxiaMix
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.database.ProfileDataWipeState
import cn.edu.haut.campus.core.database.withHomeCardWipeState
import cn.edu.haut.campus.core.database.WallpaperReadScope
import cn.edu.haut.campus.core.database.XiaxiaEditExpiredException
import cn.edu.haut.campus.core.database.XiaxiaMixWriteToken
import cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiAction
import cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiState
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update

/** 主题与外观分区状态 holder；只聚合偏好并委托分区写动作。 */
class SettingsThemeViewModel internal constructor(
    private val session: ActiveSession,
    private val sessions: AccountSessionCoordinator,
    private val preferencesFlow: Flow<AppPreferencesState>,
    private val writeLayout: suspend (ProfileDataWipeState, HomeCardLayout, HomeCardLayout?, () -> Boolean) -> Boolean =
        session.repository.campusServicesRepository::commitHomeCardLayout
) : ProfileSessionScopedViewModel(session.repository, sessions.states), SettingsThemeUiAction {
    constructor(session: ActiveSession, sessions: AccountSessionCoordinator) :
        this(session, sessions, session.repository.campusServicesRepository.preferencesFlow)

    private val repository = session.repository
    private val layoutAttempt = AtomicLong()
    private val mutableUiState = MutableStateFlow(SettingsThemeUiState())
    val uiState: StateFlow<SettingsThemeUiState> = mutableUiState.asStateFlow()

    init {
        observePreferences()
    }

    private fun observePreferences() {
        val source = preferencesFlow.withHomeCardWipeState(repository.profileDataWiper).catch { failure ->
            if (failure is CancellationException || failure !is Exception) throw failure
            if (isSessionValidForEmission()) {
                mutableUiState.update {
                    it.copy(preferencesLoaded = false, layoutWipeState = null, preferencesReadFailed = true, readEpoch = it.readEpoch + 1)
                }
            }
        }
        launchSessionCollect(source) { frame ->
            mutableUiState.update {
                if (frame == null) it.copy(preferencesLoaded = false, layoutWipeState = null)
                else it.copy(prefs = frame.first, preferencesLoaded = true, preferencesReadFailed = false, layoutWipeState = frame.second)
            }
        }
    }

    fun retryPreferences() {
        if (!uiState.value.preferencesReadFailed || !isSessionValidForEmission()) return
        mutableUiState.update { it.copy(preferencesReadFailed = false) }
        observePreferences()
    }

    override suspend fun captureXiaxiaMixWriteToken(): XiaxiaMixWriteToken {
        check(uiState.value.preferencesLoaded && isSessionValidForEmission()) { "档案暂不可用，请稍后重试" }
        return sessions.captureXiaxiaMixWriteToken(session)
    }

    override suspend fun setXiaxiaMix(mix: XiaxiaMix, token: XiaxiaMixWriteToken) {
        if (!isSessionValidForEmission() || sessions.currentSnapshot() !== session) throw XiaxiaEditExpiredException()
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

    // 回执可以晚于布局值变化，但不能跨越读取失败、会话切换或档案失效。
    internal fun acceptsLayoutFeedback(source: SettingsThemeUiState) = matchesLayoutSource(source, null)

    private fun matchesLayoutSource(source: SettingsThemeUiState, expected: HomeCardLayout?): Boolean {
        val latest = uiState.value
        return source.preferencesLoaded && latest.preferencesLoaded && source.readEpoch == latest.readEpoch &&
            source.layoutWipeState === latest.layoutWipeState &&
            source.layoutWipeState === repository.profileDataWiper.wipeState.value &&
            (expected == null || HomeCardLayout(latest.prefs) == expected) &&
            isSessionValidForEmission() && sessions.currentSnapshot() === session
    }

    // 在点击时登记顺序。后一次失败也不能让尚未通过存储转换检查的旧操作重新生效。
    internal fun prepareHomeCardLayout(
        source: SettingsThemeUiState,
        replacement: HomeCardLayout?
    ): (suspend () -> Boolean)? {
        val wipe = source.layoutWipeState ?: return null
        if (!acceptsLayoutFeedback(source)) return null
        val attempt = layoutAttempt.incrementAndGet()
        val expected = HomeCardLayout(source.prefs)
        fun current() = matchesLayoutSource(source, expected) && layoutAttempt.get() == attempt
        return {
            current() && writeLayout(wipe, expected, replacement, ::current) && acceptsLayoutFeedback(source)
        }
    }

    override suspend fun commitHomeCardLayout(source: SettingsThemeUiState, replacement: HomeCardLayout?): Boolean =
        prepareHomeCardLayout(source, replacement)?.invoke() == true

    override fun resetStateForInvalidSession() {
        mutableUiState.value = SettingsThemeUiState()
    }

    companion object {
        internal fun key(active: ActiveSession): String =
            "settings-theme-" + active.profileId + "-" + active.generation + "-" + System.identityHashCode(active)

        fun factory(
            session: ActiveSession,
            sessions: AccountSessionCoordinator
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsThemeViewModel(session, sessions) }
        }
    }
}
