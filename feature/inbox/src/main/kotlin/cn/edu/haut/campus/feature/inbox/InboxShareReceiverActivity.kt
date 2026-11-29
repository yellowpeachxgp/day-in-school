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
import androidx.core.content.IntentCompat
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 分享接收入口（ACTION_SEND/SEND_MULTIPLE）。文本直接进规则解析器；
 * 图片/PDF 原件入 blob_store 后走 W2-04 OCR/嵌入文本抽取。摄取完成跳回收件箱 overlay。
 * 全程不联网；OCR 失败只影响该条目状态，不丢原件。
 */
class InboxShareReceiverActivity : ComponentActivity() {

    private lateinit var runtime: InboxRuntime
    private var sourceScope: AccountBackgroundScope? = null
    private val uiState = mutableStateOf(ShareReceiverState.PROCESSING)
    private val detailText = mutableStateOf("正在导入…")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sessions = AccountSessionCoordinator.getInstance(applicationContext)
        val session = sessions.currentSnapshot()?.takeIf { active ->
            savedInstanceState == null ||
                (active.profileId == savedInstanceState.getString(SHARE_PROFILE) &&
                    active.generation == savedInstanceState.getLong(SHARE_GENERATION))
        }
        sourceScope = session?.let(AccountBackgroundScope::from)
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
        if (session == null) {
            showError(if (savedInstanceState != null) "身份已切换，本次导入已取消" else "请先打开应用初始化身份")
            return
        }
        runtime = InboxRuntime.current(session) ?: InboxRuntime.bind(applicationContext, session)
        val intake = lifecycleScope.launch { handleIntent(intent) }
        lifecycleScope.launch {
            sessions.states.first { sessions.currentSnapshot() != session }
            if (!isFinishing) {
                intake.cancel()
                showError("身份已切换，本次导入已取消")
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        sourceScope?.let {
            outState.putString(SHARE_PROFILE, it.profileId)
            outState.putLong(SHARE_GENERATION, it.epoch)
        }
        super.onSaveInstanceState(outState)
    }

    private enum class ShareReceiverState { PROCESSING, DONE, ERROR }

    private suspend fun handleIntent(intent: Intent?) {
        if (intent == null) {
            showError("没有收到分享内容")
            return
        }
        try {
            when {
                intent.action == Intent.ACTION_SEND &&
                    (intent.type == "text/plain" || intent.hasExtra(Intent.EXTRA_TEXT) && !intent.hasExtra(Intent.EXTRA_STREAM)) -> {
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
                    if (text.isBlank()) {
                        showError("分享的文本为空")
                        return
                    }
                    when (val outcome = runtime.ingestText(text, InboxOrigin.SHARE_SHEET)) {
                        is InboxIngestOutcome.Created -> openInbox("已导入，生成 " + outcome.proposalCount + " 条待确认候选")
                        is InboxIngestOutcome.Duplicate -> openInbox("相同内容此前已导入，未重复创建")
                        is InboxIngestOutcome.ParseFailed -> openInbox("已保存原件，但未识别出可执行内容")
                        is InboxIngestOutcome.Rejected -> showRejected(outcome.reasonKind)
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
                        val mime = intent.type?.takeUnless { '*' in it }
                            ?: contentResolver.getType(uri) ?: "application/octet-stream"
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
                            is InboxIngestOutcome.Rejected -> {
                                if (outcome.reasonKind == "session-changed") {
                                    showRejected(outcome.reasonKind)
                                    return
                                }
                                failures += 1
                            }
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
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            showError("读取或保存分享内容失败")
        }
    }

    private fun collectStreams(intent: Intent): List<Uri> {
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            return IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        }
        return listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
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

    private suspend fun openInbox(message: String) {
        val expected = sourceScope ?: return
        val opened = runtime.withCurrentSession {
            // 显式跳回主 Activity，并让现有深链守卫复核分享启动时的身份。
            val launch = Intent().apply {
                component = android.content.ComponentName(packageName, "cn.edu.haut.campus.MainActivity")
                putExtra("extra_overlay_route", "inbox")
                expected.attach(this)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            runCatching { startActivity(launch) }.isSuccess
        }
        when (opened) {
            true -> finish()
            false -> {
                uiState.value = ShareReceiverState.DONE
                detailText.value = message
            }
            null -> showRejected("session-changed")
        }
    }

    private fun showRejected(kind: String) {
        showError(when (kind) {
            "session-changed" -> "身份已切换，本次导入已取消"
            "text-size-invalid" -> "分享文本超出大小上限"
            else -> "无法导入分享内容"
        })
    }

    private fun showError(message: String) {
        uiState.value = ShareReceiverState.ERROR
        detailText.value = message
    }
    private companion object {
        const val SHARE_PROFILE = "inbox.share.profile"
        const val SHARE_GENERATION = "inbox.share.generation"
    }
}
