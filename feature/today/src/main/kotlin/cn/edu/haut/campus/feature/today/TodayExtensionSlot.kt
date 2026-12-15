package cn.edu.haut.campus.feature.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.database.ExtensionPluginRuntimeRegistry
import cn.edu.haut.campus.core.uiruntime.VerifiedExtensionSlot
import cn.edu.haut.campus.core.uiruntime.rememberExtensionUiContributions

/** home.cards 宿主槽位绑定；只读取 W6-01a 验签安装状态，不走 CampusRepository 生命周期兼容外观。 */
@Composable
fun TodayExtensionSlot(
    profileId: String,
    schoolId: String,
    sessionGeneration: Long?,
    onNavigateToParcelHub: () -> Unit,
    onNavigateToLibrarySeats: () -> Unit,
    onNavigateToLibraryCatalog: () -> Unit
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
        slotId = "home.cards",
        contributions = contributions,
        allowedHostRoutes = setOf("parcel.hub", "library.seats", "library.catalog"),
        onOpenHostRoute = { route ->
            when (route) {
                "parcel.hub" -> onNavigateToParcelHub()
                "library.seats" -> onNavigateToLibrarySeats()
                "library.catalog" -> onNavigateToLibraryCatalog()
            }
        }
    )
}
