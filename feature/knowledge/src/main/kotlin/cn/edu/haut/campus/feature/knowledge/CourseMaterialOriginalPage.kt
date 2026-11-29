package cn.edu.haut.campus.feature.knowledge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.math.roundToInt

private const val ORIGINAL_PREVIEW_MAX_SIDE = 1800

/** 仅在本机渲染当前资料页，位图预算独立于 OCR 输入预算。 */
internal fun renderCourseMaterialOriginalPage(
    context: Context,
    bytes: ByteArray,
    pdf: Boolean,
    pageIndex: Int
): Bitmap {
    if (pdf) return renderPdfPage(context, bytes, pageIndex)
    require(pageIndex == 0) { "照片原件只有一页" }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "原件图片无法解码" }
    var sampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > ORIGINAL_PREVIEW_MAX_SIDE) {
        sampleSize *= 2
    }
    return requireNotNull(
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleSize }
        )
    ) { "原件图片无法解码" }
}

private fun renderPdfPage(context: Context, bytes: ByteArray, pageIndex: Int): Bitmap {
    val scratch = File.createTempFile("knowledge-review-", ".pdf", context.cacheDir)
    try {
        scratch.writeBytes(bytes)
        val descriptor = ParcelFileDescriptor.open(scratch, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = try {
            // PdfRenderer 需要可寻址描述符，打开后即移除本机临时文件的目录项。
            check(scratch.delete()) { "无法释放 PDF 临时文件" }
            PdfRenderer(descriptor)
        } catch (error: Throwable) {
            descriptor.close()
            throw error
        }
        return renderer.use {
            it.openPage(pageIndex).use { page ->
                val scale = ORIGINAL_PREVIEW_MAX_SIDE.toFloat() / maxOf(page.width, page.height)
                val bitmap = Bitmap.createBitmap(
                    (page.width * scale).roundToInt().coerceAtLeast(1),
                    (page.height * scale).roundToInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    } finally {
        if (scratch.exists()) scratch.delete()
    }
}
