package cn.edu.haut.campus.feature.settings.cloud.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.database.CloudAccountBookings
import cn.edu.haut.campus.core.database.InstalledExtensionPluginEntity
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 云账号与扩展页外部数据不可变渲染快照。 */
@Immutable
data class XPeachCloudUiState(
    val matrix: SettingsUiMatrix = SettingsUiMatrix.Content,
    val accountBookings: CloudAccountBookings? = null,
    val cloudUnlinkNeedsVerification: Boolean = false,
    val plugins: List<InstalledExtensionPluginEntity> = emptyList()
)
