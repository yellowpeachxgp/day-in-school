package cn.edu.haut.campus.core.uiruntime

import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 正式页面的共用入口。切换会话、撤权或停用都会取消未完成的读取，并关闭已展示的内容。 */
@Composable
fun VerifiedExtensionSlot(
    installer: ExtensionPluginInstaller,
    schoolId: String,
    sessionGeneration: Long,
    slotId: String,
    contributions: List<ExtensionUiContribution>,
    modifier: Modifier = Modifier,
    showEmptyState: Boolean = false,
    allowedHostRoutes: Set<String> = emptySet(),
    onOpenHostRoute: ((String) -> Unit)? = null
) {
    val revision = installer.revision.collectAsState().value
    val context = LocalContext.current
    val routes = if (onOpenHostRoute == null) emptySet() else allowedHostRoutes
    val navigate by rememberUpdatedState(onOpenHostRoute)
    key(installer, schoolId, sessionGeneration, slotId, routes, revision) {
        val scope = rememberCoroutineScope()
        var detail by remember { mutableStateOf<String?>(null) }
        val handler = DeclarativeCommandHandler { command ->
            scope.launch {
                if (installer.revision.value != revision) return@launch
                val action = withContext(Dispatchers.IO) {
                    VerifiedShowDataExecutor.verify(installer, schoolId, command, slotId, routes)
                }
                if (action == null || installer.revision.value != revision) {
                    Toast.makeText(context, "扩展或授权已变化，请重新打开卡片", Toast.LENGTH_LONG).show()
                    return@launch
                }
                androidDeclarativeCommandHandler(
                    context = context,
                    onOpenHostRoute = { navigate?.invoke(it) },
                    onShowData = { detail = action.text }
                ).invoke(action.command)
            }
        }
        ExtensionSlotHost(
            slotId = slotId,
            contributions = contributions,
            modifier = modifier,
            showEmptyState = showEmptyState,
            allowedHostRoutes = routes,
            onCommand = handler
        )
        detail?.let { text ->
            AlertDialog(
                onDismissRequest = { detail = null },
                title = { Text("扩展提供的校园信息") },
                text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { CampusTextButton(label = "关闭", onClick = { detail = null }) }
            )
        }
    }
}
