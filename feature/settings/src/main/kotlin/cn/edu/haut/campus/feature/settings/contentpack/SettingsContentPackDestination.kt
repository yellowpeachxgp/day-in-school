package cn.edu.haut.campus.feature.settings.contentpack

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsContentPackDestination(repository: CampusRepository, onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val sessions = remember(context) { AccountSessionCoordinator.getInstance(context) }
    val state by sessions.states.collectAsStateWithLifecycle()
    val active = (state as? AccountSessionState.Ready)?.active
        ?.takeIf { it.repository === repository && it.generation == repository.sessionGeneration }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            if (active == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("当前档案尚未就绪") }
            } else {
                val pins by produceState<ConfiguredContentPackTrust?>(null, active) {
                    value = ConfiguredContentPackTrust(withContext(Dispatchers.IO) {
                        readHostContentPackTrust(context, active.school.id)
                    })
                }
                val configuration = pins
                if (configuration == null) {
                    val reducedMotion = LocalReducedMotion.current
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (reducedMotion) {
                            CircularProgressIndicator(
                                progress = { MotionTokens.ReducedMotionStaticLoadingProgress }
                            )
                        } else {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    AccountContentPackCatalogRoute(active, sessions, configuration.root, onClose)
                }
            }
        }
    }
}

private data class ConfiguredContentPackTrust(val root: DataPackTrustRoot?)

/** 宿主构建预置的学校键表。没有该资产或映射时，只开放目录浏览。 */
private fun readHostContentPackTrust(context: Context, school: SchoolId): DataPackTrustRoot? =
    runCatching {
        context.assets.open("content-packs/trusted-publishers.json").use { input ->
            decodeHostContentPackTrust(input, school)
        }
    }.getOrNull()

/** JSON 顶层为学校 ID 到 Ed25519 公钥 Base64 数组的映射。包内文件及云响应不参与。 */
internal fun decodeHostContentPackTrust(input: InputStream, school: SchoolId): DataPackTrustRoot? {
    val cap = 16 * 1024
    val bytes = ByteArray(cap + 1)
    var size = 0
    while (size < bytes.size) {
        val count = input.read(bytes, size, bytes.size - size)
        if (count <= 0) break
        size += count
    }
    if (size !in 1..cap) return null
    return runCatching {
        val config = Json.parse(bytes.decodeToString(0, size, throwOnInvalidSequence = true), cap) as? JsonValue.Obj
            ?: return null
        val entries = config.arr(school.value)?.takeIf { it.size in 1..8 } ?: return null
        val keys = entries.map { it.stringOrNull()?.takeIf { value -> value.length in 40..128 } ?: return null }
        DataPackTrustRoot(keys)
    }.getOrNull()
}
