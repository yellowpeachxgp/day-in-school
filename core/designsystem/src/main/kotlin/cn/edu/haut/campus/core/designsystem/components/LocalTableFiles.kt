package cn.edu.haut.campus.core.designsystem.components

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 文件权限只使用本次用户选择。取消或切出页面后不回填数据，也不保留文档地址。 */
@Composable
fun OpenLocalTableButton(onRead: (String) -> Unit) {
    if (LocalActivityResultRegistryOwner.current == null) return
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openInputStream(uri)).use { input ->
                        val bytes = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(bytes.size() + count <= 4_000_000)
                            bytes.write(buffer, 0, count)
                        }
                        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
                    }
                }
                require(text.isNotBlank() && '\u0000' !in text)
                onRead(text)
                message = ""
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "读取失败，请选择非空、使用 UTF-8 编码且不超过 4 MB 的表格文本"
            } finally {
                busy = false
            }
        }
    }
    CampusTextButton(
        label = if (busy) "正在读取…" else "选择 CSV 或制表符文件",
        onClick = {
            if (!busy) try {
                launcher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
            } catch (_: android.content.ActivityNotFoundException) {
                message = "当前设备没有文件选择器，请改用粘贴"
            }
        }
    )
    if (message.isNotEmpty()) Text(message)
}

/** 收到用户选择的目标后才写入点击时的快照，避免切换档案、删除方案后改写为其他内容。 */
@Composable
fun SaveLocalTableButton(label: String, fileName: String, csv: () -> String) {
    if (LocalActivityResultRegistryOwner.current == null) return
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val snapshot = pending
        pending = null
        if (uri != null && snapshot != null) scope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    requireNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter().use { out ->
                        out.write("\uFEFF")
                        out.write(snapshot)
                    }
                }
                "文件已导出"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "导出未完成，请检查存储空间后重试"
            }
        }
    }
    CampusTextButton(label = label, onClick = {
        if (pending == null) try {
            message = ""
            pending = csv()
            launcher.launch(fileName)
        } catch (_: Exception) {
            pending = null
            message = "无法创建文档，请检查文件选择器"
        }
    })
    if (message.isNotEmpty()) Text(message)
}
