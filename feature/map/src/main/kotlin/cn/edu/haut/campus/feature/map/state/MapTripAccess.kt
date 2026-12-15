package cn.edu.haut.campus.feature.map.state

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests

internal enum class MapTripMode { REPLAY, COMPARE }

/** 只记本机当前档案的回放开关。页面、时间流订阅和播放游标均不跨会话恢复。 */
internal class MapTripAccess(context: Context, scope: SchoolAccountScope) {
    private val store = context.applicationContext.getSharedPreferences("cis_map_tools", Context.MODE_PRIVATE)
    private val key = Digests.sha256Hex(scope.schoolId.value, scope.profileId.value, scope.accountId.value)
    var replayEnabled by mutableStateOf(store.getBoolean(key, false))
        private set
    var mode by mutableStateOf<MapTripMode?>(null)
        private set

    fun changeReplay(enabled: Boolean) {
        if (!enabled && mode == MapTripMode.REPLAY) close()
        replayEnabled = enabled
        val editor = store.edit()
        if (enabled) editor.putBoolean(key, true) else editor.remove(key)
        editor.apply()
    }

    fun open(request: MapTripMode) {
        if (request == MapTripMode.COMPARE || replayEnabled) mode = request
    }

    fun close() {
        mode = null
    }

    fun clear() {
        close()
        changeReplay(false)
    }
}
