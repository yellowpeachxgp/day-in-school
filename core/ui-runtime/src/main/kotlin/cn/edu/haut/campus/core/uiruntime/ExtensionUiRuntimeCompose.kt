package cn.edu.haut.campus.core.uiruntime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 切换学校或安装状态变化后，旧卡片立即退出组合，等待后台重新验签。 */
@Composable
fun rememberExtensionUiContributions(
    installer: ExtensionPluginInstaller,
    schoolId: String
): List<ExtensionUiContribution> {
    val revision by installer.revision.collectAsState()
    val loader = remember(installer, schoolId) { ExtensionUiPackageLoader(installer, schoolId) }
    return key(loader, revision) {
        val contributions by produceState<List<ExtensionUiContribution>>(initialValue = emptyList()) {
            value = withContext(Dispatchers.IO) { loader.loadContributions() }
        }
        contributions
    }
}

/** 只执行已经通过槽位和授权核对的声明式命令。 */
fun androidDeclarativeCommandHandler(
    context: Context,
    onOpenHostRoute: (String) -> Unit = {},
    onShowData: (ResolvedDeclarativeCommand) -> Unit = {}
): DeclarativeCommandHandler = DeclarativeCommandHandler { command ->
    when (command.type) {
        "open_url" -> runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(command.target)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure {
            Toast.makeText(context, "无法打开链接，请检查是否已安装浏览器", Toast.LENGTH_LONG).show()
        }
        "open_host_route" -> onOpenHostRoute(command.target)
        "show_data" -> onShowData(command)
    }
}
