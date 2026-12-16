package cn.edu.haut.campus.feature.inbox.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.inbox.ExtractedTextLine
import cn.edu.haut.campus.core.inbox.InboxLineBounds
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.core.vault.StoredBlob
import cn.edu.haut.campus.feature.inbox.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TEXT_PAGE_LENGTH = 4000
private const val MAX_IMAGE_EDGE = 1600

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InboxOriginalDialog(
    original: StoredBlob,
    evidence: ExtractedTextLine?,
    canRead: (StoredBlobRef) -> Boolean,
    onClose: () -> Unit
) {
    val cache = LocalContext.current.cacheDir
    var page by remember(original) {
        mutableIntStateOf(if (original.ref.mimeType == "application/pdf") evidence?.pageIndex ?: 0 else 0)
    }
    var data by remember(original, page) { mutableStateOf<OriginalPage?>(null) }
    var failed by remember(original, page) { mutableStateOf(false) }
    LaunchedEffect(original, page) {
        val rendered = withContext(Dispatchers.IO) {
            if (canRead(original.ref)) runCatching {
                readPage(original, cache, page, evidence?.takeIf { it.pageIndex == page }?.bounds)
            }.getOrNull() else null
        }
        if (!canRead(original.ref)) {
            rendered?.bitmap?.recycle()
            onClose()
            return@LaunchedEffect
        }
        data = rendered
        failed = rendered == null
    }
    XPeachAlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.testTag("inbox_original_dialog"),
        title = {
            Text(
                text = stringResource(R.string.cis_inbox_original_dialog_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
            ) {
                val current = data
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = TouchTargetTokens.StateCardMaxWidth),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        failed -> CampusStateView(
                            state = CampusViewState.Error(
                                title = stringResource(R.string.cis_inbox_original_failed_title),
                                description = stringResource(R.string.cis_inbox_original_failed_desc),
                                retryable = false
                            ),
                            compact = true
                        )
                        current == null -> CampusStateView(
                            state = CampusViewState.Loading(
                                title = stringResource(R.string.cis_inbox_original_loading_title),
                                description = stringResource(R.string.cis_inbox_original_loading_desc),
                                progress = MotionTokens.ReducedMotionStaticLoadingProgress
                            ),
                            compact = true
                        )
                        current.bitmap != null -> Image(
                            bitmap = current.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cis_inbox_original_page_a11y, page + 1),
                            modifier = Modifier.fillMaxWidth()
                        )
                        current.text != null -> Text(
                            text = current.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
                if (current != null && current.pageCount > 1) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        CampusTextButton(
                            label = stringResource(R.string.cis_inbox_original_prev_page),
                            onClick = { page-- },
                            enabled = page > 0
                        )
                        Text(
                            text = stringResource(
                                R.string.cis_inbox_original_page_indicator,
                                page + 1,
                                current.pageCount
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = SpacingTokens.Lg)
                        )
                        CampusTextButton(
                            label = stringResource(R.string.cis_inbox_original_next_page),
                            onClick = { page++ },
                            enabled = page + 1 < current.pageCount
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_inbox_action_close),
                onClick = onClose,
                modifier = Modifier.testTag("inbox_original_close_button")
            )
        }
    )
}

private data class OriginalPage(val pageCount: Int, val bitmap: Bitmap? = null, val text: String? = null)

private fun readPage(original: StoredBlob, cache: File, page: Int, bounds: InboxLineBounds?): OriginalPage? {
    if (original.ref.byteCount !in 1L..InboxIngestDecisions.MAX_ORIGINAL_BYTES.toLong()) return null
    val bytes = original.content()
    val mime = original.ref.mimeType
    return when {
        mime == "text/plain" -> {
            val pages = bytes.toString(Charsets.UTF_8).chunked(TEXT_PAGE_LENGTH)
            OriginalPage(pages.size, text = pages.getOrNull(page).orEmpty())
        }
        mime.startsWith("image/") -> readImage(bytes)?.let {
            it.highlight(bounds, it.width.toFloat(), it.height.toFloat())
            OriginalPage(1, bitmap = it)
        }
        mime == "application/pdf" -> readPdfPage(bytes, cache, page, bounds)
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
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inMutable = true
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private fun Bitmap.highlight(bounds: InboxLineBounds?, sx: Float, sy: Float) {
    if (bounds == null) return
    val paint = Paint().apply {
        color = ColorTokens.Provenance.EstimatedLight.accent.toArgb()
        alpha = 80
    }
    Canvas(this).drawRect(bounds.left * sx, bounds.top * sy, bounds.right * sx, bounds.bottom * sy, paint)
}

private fun readPdfPage(bytes: ByteArray, cache: File, page: Int, bounds: InboxLineBounds?): OriginalPage =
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
                    bitmap.eraseColor(ColorTokens.CardLight.toArgb())
                    pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap.highlight(bounds, bitmap.width.toFloat() / pdfPage.width, bitmap.height.toFloat() / pdfPage.height)
                    OriginalPage(renderer.pageCount, bitmap = bitmap)
                }
            }
        }
    }
