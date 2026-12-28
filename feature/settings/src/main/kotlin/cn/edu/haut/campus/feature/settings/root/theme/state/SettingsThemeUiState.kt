package cn.edu.haut.campus.feature.settings.root.theme.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.ProfileDataWipeState
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 设置「主题与外观」分区不可变渲染快照。 */
@Immutable
data class SettingsThemeUiState(
    val matrix: SettingsUiMatrix = SettingsUiMatrix.Content,
    val prefs: AppPreferencesState = AppPreferencesState(),
    val preferencesLoaded: Boolean = false,
    val preferencesReadFailed: Boolean = false,
    // 即使重试读回相同布局，失败前的编辑动作也不能借用新订阅。
    val readEpoch: Long = 0,
    val layoutWipeState: ProfileDataWipeState? = null
)
