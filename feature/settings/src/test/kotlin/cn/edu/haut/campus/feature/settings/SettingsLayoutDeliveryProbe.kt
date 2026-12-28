package cn.edu.haut.campus.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.feature.settings.root.theme.SettingsThemeViewModel
import cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

/** 只拦截交给设置页的那份订阅，独立重读存储、写入和擦除屏障都照常运行。 */
internal class SettingsLayoutDeliveryProbe(val mode: Mode) {
    enum class Mode { LIVE, HOLD, HOLD_AND_STOP }
    enum class Pending { EMISSION, RELEASE, UI_STATE, LIFECYCLE, COLLECTION, COMPOSITION, ROW }
    data class Diagnosis(val pending: Pending?, val message: String)

    private class Page : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    val release = CompletableDeferred<Unit>()
    @Volatile var emitted = false
        private set
    @Volatile var forwarded = false
        private set
    private lateinit var owner: LifecycleOwner
    private lateinit var collected: State<SettingsThemeUiState>
    private var composed: HomeCardLayout? = null

    fun observe(source: Flow<AppPreferencesState>, target: HomeCardLayout) = source.onEach {
        if (HomeCardLayout(it) == target) {
            emitted = true
            if (mode != Mode.LIVE) release.await()
            forwarded = true
        }
    }

    @Composable
    fun Screen(model: SettingsThemeViewModel, content: @Composable () -> Unit) {
        val page = if (mode == Mode.HOLD_AND_STOP) remember { Page() } else LocalLifecycleOwner.current
        CompositionLocalProvider(LocalLifecycleOwner provides page) {
            ObserveComposition(model)
            content()
        }
    }

    // 与真实路由同源、同生命周期，单独重组。对照帧不能代替路由的语义断言。
    @Composable
    private fun ObserveComposition(model: SettingsThemeViewModel) {
        val page = LocalLifecycleOwner.current
        val state = model.uiState.collectAsStateWithLifecycle()
        val frame = state.value
        SideEffect {
            owner = page
            collected = state
            composed = frame.layout()
        }
    }

    fun moveTo(state: Lifecycle.State) {
        (owner as Page).lifecycle.currentState = state
    }

    val stopped get() = owner.lifecycle.currentState == Lifecycle.State.CREATED

    private fun SettingsThemeUiState.layout() = if (preferencesLoaded) HomeCardLayout(prefs) else null

    fun pageShows(layout: HomeCardLayout) = collected.value.layout() == layout && composed == layout

    // 只输出阶段和布尔值，避免把整份档案偏好写入报告。
    fun diagnose(model: SettingsThemeViewModel, target: HomeCardLayout, row: Boolean): Diagnosis {
        val state = model.uiState.value
        val lifecycle = owner.lifecycle.currentState
        val received = collected.value.layout() == target
        val applied = composed == target
        val updated = state.layout() == target
        val pending = when {
            !emitted -> Pending.EMISSION
            !forwarded -> Pending.RELEASE
            !updated -> Pending.UI_STATE
            !lifecycle.isAtLeast(Lifecycle.State.STARTED) -> Pending.LIFECYCLE
            !received -> Pending.COLLECTION
            !applied -> Pending.COMPOSITION
            !row -> Pending.ROW
            else -> null
        }
        return Diagnosis(pending, "布局时序 存储及提示已验证 偏好发射=$emitted 已放行=$forwarded " +
            "读取失败=${state.preferencesReadFailed} uiState=$updated 生命周期=$lifecycle " +
            "对照收集=$received 对照重组=$applied 目标行=$row 首个待更新环节=$pending")
    }
}
