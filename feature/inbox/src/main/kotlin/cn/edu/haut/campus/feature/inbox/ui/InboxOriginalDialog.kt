package cn.edu.haut.campus.feature.inbox.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.core.vault.StoredBlob
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TEXT_PAGE_LENGTH = 4000
private const val MAX_IMAGE_EDGE = 1600

@Composable
internal fun InboxOriginalDialog(
    original: StoredBlob,
    canRead: (StoredBlobRef) -> Boolean,
    onClose: () -> Unit
) {
    val cache = LocalContext.current.cacheDir
    var page by remember(original) { mutableIntStateOf(0) }
    var data by remember(original, page) { mutableStateOf<OriginalPage?>(null) }
    var failed by remember(original, page) { mutableStateOf(false) }
    LaunchedEffect(original, page) {
        val rendered = withContext(Dispatchers.IO) {
            if (canRead(original.ref)) runCatching { readPage(original, cache, page) }.getOrNull() else null
        }
        if (!canRead(original.ref)) {
            rendered?.bitmap?.recycle()
            onClose()
            return@LaunchedEffect
        }
        data = rendered
        failed = rendered == null
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("通知原件") },
        text = {
            Column {
                val current = data
                Box(Modifier.fillMaxWidth().heightIn(max = 380.dp), contentAlignment = Alignment.Center) {
                    when {
                        failed -> Text("无法显示该原件")
                        current == null -> CircularProgressIndicator()
                        current.bitmap != null -> Image(
                            bitmap = current.bitmap.asImageBitmap(),
                            contentDescription = "原件第 ${page + 1} 页",
                            modifier = Modifier.fillMaxWidth()
                        )
                        current.text != null -> Text(current.text, Modifier.verticalScroll(rememberScrollState()))
                    }
                }
                if (current != null && current.pageCount > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { page-- }, enabled = page > 0) { Text("上一页") }
                        Text("${page + 1} / ${current.pageCount}")
                        TextButton(onClick = { page++ }, enabled = page + 1 < current.pageCount) { Text("下一页") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("关闭") } }
    )
}

private data class OriginalPage(val pageCount: Int, val bitmap: Bitmap? = null, val text: String? = null)

private fun readPage(original: StoredBlob, cache: File, page: Int): OriginalPage? {
    if (original.ref.byteCount !in 1L..InboxIngestDecisions.MAX_ORIGINAL_BYTES.toLong()) return null
    val bytes = original.content()
    val mime = original.ref.mimeType
    return when {
        mime == "text/plain" -> {
            val pages = bytes.toString(Charsets.UTF_8).chunked(TEXT_PAGE_LENGTH)
            OriginalPage(pages.size, text = pages.getOrNull(page).orEmpty())
        }
        mime.startsWith("image/") -> readImage(bytes)?.let { OriginalPage(1, bitmap = it) }
        mime == "application/pdf" -> readPdfPage(bytes, cache, page)
        else -> null
    }
}

private fun readImage(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val edge = maxOf(bounds.outWidth, bounds.outHeight)
    if (edge <= 0) return null
    var sample = 1
    while (edge / sample > MAX_IMAGE_EDGE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private fun readPdfPage(bytes: ByteArray, cache: File, page: Int): OriginalPage =
    withUnlinkedInboxPdf(cache, bytes) { fd ->
        ParcelFileDescriptor.dup(fd).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(page).use { pdfPage ->
                    val scale = minOf(1f, MAX_IMAGE_EDGE.toFloat() / maxOf(pdfPage.width, pdfPage.height))
                    val bitmap = Bitmap.createBitmap(
                        (pdfPage.width * scale).toInt().coerceAtLeast(1),
                        (pdfPage.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    OriginalPage(renderer.pageCount, bitmap = bitmap)
                }
            }
        }
    }
