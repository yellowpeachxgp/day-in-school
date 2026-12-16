package cn.edu.haut.campus.core.textextract.android

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer

/** 从原件字节在本机渲染一个零基 PDF 页，按最长边限制输出位图。 */
fun renderLocalPdfPage(context: Context, bytes: ByteArray, pageIndex: Int, maxSidePixels: Int): Bitmap {
    require(pageIndex >= 0 && maxSidePixels > 0)
    PDFBoxResourceLoader.init(context.applicationContext)
    return PDDocument.load(bytes).use { document ->
        renderPdfPage(document, pageIndex, maxSidePixels)
    }
}

internal fun renderPdfPage(document: PDDocument, pageIndex: Int, maxSidePixels: Int): Bitmap {
    require(!document.isEncrypted && pageIndex < document.numberOfPages) { "PDF 原件页不可读" }
    val box = document.getPage(pageIndex).cropBox
    require(box.width.isFinite() && box.height.isFinite() && box.width > 0f && box.height > 0f) {
        "PDF 原件页尺寸非法"
    }
    val scale = maxSidePixels / maxOf(box.width, box.height)
    require(scale.isFinite()) { "PDF 原件页缩放比例非法" }
    return PDFRenderer(document).apply { isSubsamplingAllowed = true }.renderImage(pageIndex, scale)
}
