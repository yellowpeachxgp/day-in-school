package cn.edu.haut.campus.feature.inbox

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 分享接收入口（ACTION_SEND/SEND_MULTIPLE）。文本直接进规则解析器；
 * 图片/PDF 原件入 blob_store 后走 W2-04 OCR/嵌入文本抽取。摄取完成跳回收件箱 overlay。
 * 全程不联网；OCR 失败只影响该条目状态，不丢原件。
 */
class InboxShareReceiverActivity : ComponentActivity() {

    private val uiState = mutableStateOf(ShareReceiverState.PROCESSING)
    private val detailText = mutableStateOf("正在导入…")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (uiState.value == ShareReceiverState.PROCESSING) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                    }
                    Text(detailText.value, style = MaterialTheme.typography.bodyMedium)
                    if (uiState.value != ShareReceiverState.PROCESSING) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { finish() }) { Text("关闭") }
                    }
                }
            }
        }
        lifecycleScope.launch { handleIntent(intent) }
    }

    private enum class ShareReceiverState { PROCESSING, DONE, ERROR }

    private suspend fun handleIntent(intent: Intent?) {
        if (intent == null) {
            showError("没有收到分享内容")
            return
        }
        val session = AccountSessionCoordinator.getInstance(applicationContext).currentSnapshot()
        if (session == null) {
            showError("请先打开应用完成账号初始化，再分享内容到收件箱")
            return
        }
        val runtime = InboxRuntime.current(session) ?: InboxRuntime.bind(applicationContext, session)

        try {
            when {
                intent.type == "text/plain" || intent.action == Intent.ACTION_SEND && intent.hasExtra(Intent.EXTRA_TEXT) -> {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                    if (text.isBlank()) {
                        showError("分享的文本为空")
                        return
                    }
                    if (text.length > InboxIngestDecisions.MAX_SHARED_TEXT_CHARS) {
                        showError("文本过长，已截断到解析上限")
                    }
                    when (val outcome = runtime.ingestText(text, InboxOrigin.SHARE_SHEET)) {
                        is InboxIngestOutcome.Created -> openInbox("已导入，生成 " + outcome.proposalCount + " 条待确认候选")
                        is InboxIngestOutcome.Duplicate -> openInbox("相同内容此前已导入，未重复创建")
                        is InboxIngestOutcome.ParseFailed -> openInbox("已保存原件，但未识别出可执行内容")
                        is InboxIngestOutcome.Rejected -> showError("无法导入：" + outcome.reasonKind)
                    }
                }
                intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE -> {
                    val streams = collectStreams(intent)
                    if (streams.isEmpty()) {
                        showError("没有收到可导入的文件")
                        return
                    }
                    if (streams.size > InboxIngestDecisions.MAX_SHARED_STREAMS) {
                        showError("一次最多导入 " + InboxIngestDecisions.MAX_SHARED_STREAMS + " 个文件")
                        return
                    }
                    var createdItems = 0
                    var proposals = 0
                    var duplicates = 0
                    var failures = 0
                    var unsupportedMime: String? = null
                    for (uri in streams) {
                        val mime = intent.type ?: contentResolver.getType(uri) ?: "application/octet-stream"
                        val bytes = readBytesCapped(uri)
                        if (bytes == null) {
                            failures += 1
                            continue
                        }
                        val outcome = if (mime == "application/pdf") {
                            runtime.ingest.ingestPdf(bytes, InboxOrigin.SHARE_SHEET)
                        } else if (mime.startsWith("image/")) {
                            runtime.ingest.ingestImage(bytes, mime, InboxOrigin.SHARE_SHEET)
                        } else {
                            unsupportedMime = mime
                            null
                        }
                        when (outcome) {
                            is InboxIngestOutcome.Created -> {
                                createdItems += 1
                                proposals += outcome.proposalCount
                            }
                            is InboxIngestOutcome.Duplicate -> duplicates += 1
                            is InboxIngestOutcome.ParseFailed -> createdItems += 1 // 原件已保存，可在收件箱查看
                            is InboxIngestOutcome.Rejected -> failures += 1
                            null -> failures += 1
                        }
                    }
                    when {
                        createdItems > 0 -> openInbox(
                            "已导入 " + createdItems + " 条（" + proposals + " 条待确认候选）" +
                                (if (duplicates > 0) "；" + duplicates + " 条重复未重复创建" else "")
                        )
                        duplicates > 0 -> openInbox("相同内容此前已导入，未重复创建")
                        unsupportedMime != null -> showError("暂不支持该类型（" + unsupportedMime + "）；支持文本、图片截图和 PDF")
                        else -> showError("文件过大或无法读取")
                    }
                }
                else -> showError("不支持的分享方式")
            }
        } catch (error: Exception) {
            showError("导入失败：" + error.javaClass.simpleName)
        }
    }

    private fun collectStreams(intent: Intent): List<Uri> {
        val single = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        if (single != null) return listOf(single)
        val multiple = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        return multiple?.toList() ?: emptyList()
    }

    private suspend fun readBytesCapped(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                val cap = InboxIngestDecisions.MAX_ORIGINAL_BYTES + 1
                val buffer = ByteArray(cap)
                var offset = 0
                while (offset < cap) {
                    val read = input.read(buffer, offset, cap - offset)
                    if (read <= 0) break
                    offset += read
                }
                if (offset > InboxIngestDecisions.MAX_ORIGINAL_BYTES) null else buffer.copyOf(offset)
            }
        }.getOrNull()
    }

    private fun openInbox(message: String) {
        // 借助应用内 overlay 路由回到收件箱；账号 scope 校验由 MainActivity 既有逻辑执行，
        // 必须携带 AccountBackgroundScope，否则 intent 会被按跨账号回调丢弃。
        val session = AccountSessionCoordinator.getInstance(applicationContext).currentSnapshot()
        // 启动 intent 必须直达 MainActivity 本体组件（A5 守卫）：显式 ComponentName，
        // 绝不经过可被禁用的 activity-alias 或包级 launch intent。
        val launch = Intent().apply {
            component = android.content.ComponentName(packageName, "cn.edu.haut.campus.MainActivity")
            putExtra("extra_overlay_route", "inbox")
            if (session != null) {
                cn.edu.haut.campus.core.reminder.AccountBackgroundScope.from(session).attach(this)
            }
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching {
            startActivity(launch)
            finish()
        }.onFailure {
            uiState.value = ShareReceiverState.DONE
            detailText.value = message
        }
    }

    private fun showError(message: String) {
        uiState.value = ShareReceiverState.ERROR
        detailText.value = message
    }
}
