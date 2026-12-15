package cn.edu.haut.campus.feature.settings.extension

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.database.ExtensionPluginRuntimeRegistry
import cn.edu.haut.campus.core.uiruntime.VerifiedExtensionSlot
import cn.edu.haut.campus.core.uiruntime.rememberExtensionUiContributions

/**
 * feature/settings 内六个宿主槽位共用的窄绑定。它直接使用 W6-01a 安装器 DI，
 * 不经过 CampusRepository 兼容外观执行插件生命周期或读取插件数据。
 */
@Composable
fun ExtensionPluginSlot(
    profileId: String,
    schoolId: String,
    sessionGeneration: Long?,
    slotId: String,
    modifier: Modifier = Modifier,
    showEmptyState: Boolean = false,
    allowedHostRoutes: Set<String> = emptySet(),
    onOpenHostRoute: ((String) -> Unit)? = null
) {
    if (profileId.isBlank() || schoolId.isBlank() || sessionGeneration == null) return
    val context = LocalContext.current
    val installer = remember(context, profileId, sessionGeneration) {
        ExtensionPluginRuntimeRegistry.installerForContext(context, profileId)
    }
    val contributions = rememberExtensionUiContributions(installer, schoolId)
    VerifiedExtensionSlot(
        installer = installer,
        schoolId = schoolId,
        sessionGeneration = sessionGeneration,
        slotId = slotId,
        contributions = contributions,
        modifier = modifier,
        showEmptyState = showEmptyState,
        allowedHostRoutes = allowedHostRoutes,
        onOpenHostRoute = onOpenHostRoute
    )
}
