package cn.edu.haut.campus.feature.inbox

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import androidx.core.content.IntentCompat
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.ByteArrayOutputStream
import java.io.IOException

internal data class InboxShareImportResult(val imported: Boolean, val message: String)

internal class InboxShareImport(
    private val context: Context,
    private val runtime: InboxRuntime,
    private val sessionIsCurrent: () -> Boolean
) {
    suspend fun read(intent: Intent): InboxShareImportResult = when {
        intent.action == Intent.ACTION_SEND &&
            (intent.type == "text/plain" || intent.hasExtra(Intent.EXTRA_TEXT) && !intent.hasExtra(Intent.EXTRA_STREAM)) ->
            readText(intent)
        intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE ->
            readDocuments(intent)
        else -> failed("不支持的分享方式")
    }

    private suspend fun readText(intent: Intent): InboxShareImportResult {
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        if (text.isBlank()) return failed("分享的文本为空")
        val outcome = runtime.ingestText(text, InboxOrigin.SHARE_SHEET, isAuthorized = sessionIsCurrent)
        return when (outcome) {
            is InboxIngestOutcome.Created -> imported("已导入，生成 ${outcome.proposalCount} 条待确认候选")
            is InboxIngestOutcome.Duplicate -> imported("相同内容此前已导入")
            is InboxIngestOutcome.ParseFailed -> imported("已保存原件，但未识别出可执行内容")
            is InboxIngestOutcome.Rejected -> failed(
                if (outcome.reasonKind == "text-size-invalid") "分享文本超出大小上限" else "无法导入分享内容"
            )
        }
    }

    private suspend fun readDocuments(intent: Intent): InboxShareImportResult {
        val streams = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        if (streams.isEmpty()) return failed("没有收到可导入的文件")
        if (streams.size > InboxIngestDecisions.MAX_SHARED_STREAMS) {
            return failed("一次最多导入 ${InboxIngestDecisions.MAX_SHARED_STREAMS} 个文件")
        }

        var created = 0
        var proposals = 0
        var duplicates = 0
        var needsReview = 0
        for (uri in streams) {
            val access = SharedContentAccess(context, intent, uri)
            val isAuthorized = { sessionIsCurrent() && access.canRead() }
            if (!isAuthorized()) continue
            val document = access.read(intent.type, isAuthorized) ?: continue
            val outcome = when (document.mimeType) {
                "application/pdf" -> runtime.ingest.ingestPdf(document.bytes, InboxOrigin.SHARE_SHEET, isAuthorized)
                else -> runtime.ingest.ingestImage(document.bytes, document.mimeType, InboxOrigin.SHARE_SHEET, isAuthorized)
            }
            when (outcome) {
                is InboxIngestOutcome.Created -> {
                    created++
                    proposals += outcome.proposalCount
                }
                is InboxIngestOutcome.Duplicate -> duplicates++
                is InboxIngestOutcome.ParseFailed -> needsReview++
                is InboxIngestOutcome.Rejected -> Unit
            }
        }
        return when {
            needsReview > 0 -> imported("已保存原件，$needsReview 条需到收件箱核对日期或重新识别，另有 $proposals 条候选")
            created > 0 -> imported("已导入 $created 条，生成 $proposals 条待确认候选")
            duplicates > 0 -> imported("相同内容此前已导入")
            else -> failed("文件类型不支持、超出大小上限或分享授权已失效")
        }
    }

    private fun imported(message: String) = InboxShareImportResult(true, message)
    private fun failed(message: String) = InboxShareImportResult(false, message)
}

internal data class SharedDocument(val mimeType: String, val bytes: ByteArray)

internal class SharedContentAccess(private val context: Context, intent: Intent, private val uri: Uri) {
    private val grantRead = Intent.FLAG_GRANT_READ_URI_PERMISSION
    private val includedInGrant = (intent.flags and grantRead) != 0 &&
        (intent.data == uri || intent.clipData?.let { clip ->
            (0 until clip.itemCount).any { clip.getItemAt(it).uri == uri }
        } == true)

    // EXTRA_STREAM 指出要导入的文件。必须另有系统授予的同一 content URI 临时读权限。
    fun canRead(): Boolean = uri.scheme == ContentResolver.SCHEME_CONTENT && includedInGrant &&
        context.checkUriPermission(uri, Process.myPid(), Process.myUid(), grantRead) == PackageManager.PERMISSION_GRANTED

    suspend fun read(intentType: String?, isAuthorized: () -> Boolean): SharedDocument? =
        runInterruptible(Dispatchers.IO) {
            try {
                if (!isAuthorized()) return@runInterruptible null
                val resolver = context.contentResolver
                val mime = intentType?.takeUnless { '*' in it } ?: resolver.getType(uri) ?: return@runInterruptible null
                if (mime != "application/pdf" && !mime.startsWith("image/")) return@runInterruptible null
                if (!isAuthorized()) return@runInterruptible null
                val bytes = resolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    val output = ByteArrayOutputStream()
                    val cap = InboxIngestDecisions.MAX_ORIGINAL_BYTES
                    while (true) {
                        if (Thread.currentThread().isInterrupted) return@runInterruptible null
                        val count = input.read(buffer, 0, minOf(buffer.size, cap - output.size() + 1))
                        if (count < 0) break
                        if (count == 0 || count > cap - output.size()) return@runInterruptible null
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: return@runInterruptible null
                if (bytes.isEmpty() || !isAuthorized()) null else SharedDocument(mime, bytes)
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }
}
