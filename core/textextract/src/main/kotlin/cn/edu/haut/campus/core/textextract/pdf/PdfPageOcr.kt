package cn.edu.haut.campus.core.textextract.pdf

import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.textextract.ArgbImage
import cn.edu.haut.campus.core.textextract.ExtractedText
import cn.edu.haut.campus.core.textextract.ExtractedTextLine
import cn.edu.haut.campus.core.textextract.ExtractionEngineInfo
import cn.edu.haut.campus.core.textextract.ExtractionSourceKind
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.OcrEnginePort
import cn.edu.haut.campus.core.textextract.TextBoundingBox
import cn.edu.haut.campus.core.textextract.TextCoordinateSpace
import cn.edu.haut.campus.core.textextract.TextExtractErrorKind
import cn.edu.haut.campus.core.textextract.TextExtractionContext
import cn.edu.haut.campus.core.textextract.TextExtractionException
import cn.edu.haut.campus.core.textextract.TextPoint
import cn.edu.haut.campus.core.textextract.android.renderPdfPage
import cn.edu.haut.campus.core.textextract.android.toArgbImage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val MAX_SCAN_PAGES = 64
private val pageNumber = Regex("""[-—\s]*第?\s*\d{1,4}\s*(?:页|/\s*\d{1,4})?[-—\s]*""")

internal class PdfRaster(val image: ArgbImage, val widthPt: Float, val heightPt: Float)

internal fun renderForOcr(document: PDDocument, index: Int): PdfRaster {
    val page = document.getPage(index)
    val box = page.cropBox
    val bitmap = renderPdfPage(document, index, 1600)
    return try {
        val image = bitmap.toArgbImage()
        if (page.rotation % 180 != 0) PdfRaster(image, box.height, box.width)
        else PdfRaster(image, box.width, box.height)
    } finally {
        bitmap.recycle()
    }
}

/** OCR 坐标还原为显示页的点坐标。每次只渲染一页，文档由外层统一关闭。 */
internal suspend fun completePdfPages(
    embedded: ExtractedText,
    context: TextExtractionContext,
    ocr: OcrEnginePort,
    render: (Int) -> PdfRaster
): ExtractedText {
    val count = checkNotNull(embedded.metadata.pageCount)
    val usable = embedded.lines.groupBy { it.pageIndex }.filterValues { rows ->
        rows.any { it.text.any(Char::isLetterOrDigit) && !pageNumber.matches(it.text) }
    }
    val scanCount = count - usable.size
    if (scanCount == 0) return embedded
    if (scanCount > MAX_SCAN_PAGES) {
        throw TextExtractionException(TextExtractErrorKind.INPUT_TOO_LARGE, "请将扫描件拆分后再分享")
    }
    val started = System.currentTimeMillis()
    val lines = mutableListOf<ExtractedTextLine>()
    var engine: ExtractionEngineInfo? = null
    for (page in 0 until count) {
        currentCoroutineContext().ensureActive()
        val rows = usable[page]
        if (rows != null) {
            rows.forEach { lines += it.copy(lineIndex = lines.size) }
            continue
        }
        val raster = render(page)
        val result = ocr.extractImage(ImageExtractionRequest(raster.image, context, embedded.sourceHashSha256))
        engine = result.metadata.engine
        val sx = raster.widthPt / raster.image.width
        val sy = raster.heightPt / raster.image.height
        result.lines.filter { it.text.isNotBlank() }.forEach { row ->
            lines += row.copy(
                lineIndex = lines.size,
                pageIndex = page,
                coordinateSpace = TextCoordinateSpace.PDF_POINT_TOP_LEFT,
                box = TextBoundingBox(row.box.points.map { TextPoint(it.x * sx, it.y * sy) })
            )
        }
    }
    val pdf = embedded.metadata.engine
    val model = checkNotNull(engine)
    return embedded.copy(
        sourceKind = ExtractionSourceKind.PDF_WITH_PAGE_OCR,
        lines = lines,
        plainText = lines.joinToString("\n") { it.text },
        provenance = embedded.provenance.copy(
            sourceSystem = "pdfbox-android-page-ocr",
            completeness = if (lines.isEmpty()) SnapshotCompleteness.EMPTY_CONFIRMED else SnapshotCompleteness.COMPLETE
        ),
        metadata = embedded.metadata.copy(
            engine = model.copy(
                engineName = pdf.engineName + "+" + model.engineName,
                engineVersion = pdf.engineVersion + "+" + model.engineVersion
            ),
            durationMs = embedded.metadata.durationMs + (System.currentTimeMillis() - started).coerceAtLeast(0),
            warnings = if (lines.isEmpty()) listOf("未识别到文字，请核对原件") else emptyList()
        )
    )
}
