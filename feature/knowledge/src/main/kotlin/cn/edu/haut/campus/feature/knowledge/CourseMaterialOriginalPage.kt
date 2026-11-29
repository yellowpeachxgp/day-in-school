package cn.edu.haut.campus.feature.knowledge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import cn.edu.haut.campus.core.textextract.android.renderLocalPdfPage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.IOException

private const val ORIGINAL_PREVIEW_MAX_SIDE = 1800

internal fun inspectLocalCoursePdfPageCount(context: Context, bytes: ByteArray): Int {
    PDFBoxResourceLoader.init(context.applicationContext)
    try {
        return PDDocument.load(bytes).use { document ->
            val pageCount = document.numberOfPages
            require(!document.isEncrypted && pageCount > 0 && document.pages.count() == pageCount) {
                "PDF 原件不可核对"
            }
            pageCount
        }
    } catch (_: NoClassDefFoundError) {
        throw IOException("当前环境无法读取 PDF 原件")
    }
}

/** 仅在本机渲染当前资料页，位图预算独立于 OCR 输入预算。 */
internal fun renderCourseMaterialOriginalPage(
    context: Context,
    bytes: ByteArray,
    pdf: Boolean,
    pageIndex: Int
): Bitmap {
    if (pdf) return renderLocalPdfPage(context, bytes, pageIndex, ORIGINAL_PREVIEW_MAX_SIDE)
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
