package cn.edu.haut.campus.feature.knowledge

import android.graphics.Color
import androidx.room.Room
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeQaRequest
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.textextract.pdf.PdfBoxTextExtractor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CourseMaterialOriginalPageTest {
    @Test
    fun rendersTheRequestedPdfOriginalPageInThePreviewBudget() {
        val bytes = mixedCoursePdf()
        val context = RuntimeEnvironment.getApplication()
        assertEquals(2, inspectLocalCoursePdfPageCount(context, bytes))
        val page = renderCourseMaterialOriginalPage(
            context, bytes, pdf = true, pageIndex = 1
        )
        try {
            val pixel = page.getPixel(page.width / 2, page.height / 2)
            assertTrue(Color.red(pixel) < 100 && Color.green(pixel) < 100 && Color.blue(pixel) < 100)
            assertEquals(1800, page.width)
            assertEquals(900, page.height)
        } finally {
            page.recycle()
            bytes.fill(0)
        }
    }

    @Test
    fun originalTextIsTheOnlyIndexedPageWithScanOrBlankSecondPage(): Unit = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val scope = SchoolAccountScope(SchoolId("fixture"), AccountId("fixture-pdf"), ProfileId("fixture-pdf"))
        val course = CourseAssociation(courseId = "fixture-pdf", courseName = "合成课程", teachingWeek = 1)
        val pdfExtractor = PdfBoxTextExtractor { PDFBoxResourceLoader.init(context) }
        val extractor = object : TextExtractPort {
            override suspend fun extractImage(request: ImageExtractionRequest) = error("此处只抽取 PDF")
            override suspend fun extractPdf(request: PdfExtractionRequest) = pdfExtractor.extractPdf(request)
            override fun close() = Unit
        }
        val ai = object : AiProviderPort {
            override suspend fun preview(scope: SchoolAccountScope, req: AiRequest) = error("原件核对只在本机进行")
            override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken) =
                error("原件核对不发送")
        }
        val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java).build()
        try {
            val repository = KnowledgeRuntimeFactory.create(database, scope, extractor)
            KnowledgeQaService(repository, ai).use { service ->
                for ((blank, word) in listOf(false to "Matrix", true to "Vector", true to null)) {
                    val bytes = mixedCoursePdf(blank, word)
                    try {
                        val material = service.archiveMaterial(
                            ArchiveMaterialRequest(
                                scope = scope, course = course, kind = CourseMaterialKind.PDF, title = "合成课件",
                                note = null, fileName = "fixture.pdf", mimeType = "application/pdf", contentBytes = bytes
                            )
                        )
                        val review = checkNotNull(service.loadExtractionReview(scope, material.id, course.courseId) {
                            inspectLocalCoursePdfPageCount(context, it)
                        })
                        assertEquals(2, review.pageCount)
                        val indexedPages = if (word == null) emptyList() else listOf(0)
                        assertEquals(indexedPages, review.lines.map { it.pageIndex })
                        val term = word ?: "扫描"
                        assertTrue(repository.searchMaterials(scope, term).isEmpty())
                        val original = checkNotNull(service.readReviewOriginal(review))
                        try {
                            val secondPage = renderCourseMaterialOriginalPage(context, original, pdf = true, pageIndex = 1)
                            try {
                                val pixel = secondPage.getPixel(secondPage.width / 2, secondPage.height / 2)
                                if (blank) assertEquals(Color.WHITE, pixel)
                                else assertTrue(Color.red(pixel) < 100 && Color.green(pixel) < 100 && Color.blue(pixel) < 100)
                            } finally {
                                secondPage.recycle()
                            }
                        } finally {
                            original.fill(0)
                        }
                        service.confirmExtraction(review)
                        assertEquals(indexedPages, repository.searchMaterials(scope, term).map { it.pageIndex })
                        val request = KnowledgeQaRequest(scope = scope, question = term, courseId = course.courseId)
                        assertEquals(indexedPages, service.prepare(request).evidence.map { it.pageIndex })
                    } finally {
                        bytes.fill(0)
                    }
                }
            }
        } finally {
            database.close()
        }
    }
}

/** 合成两页 PDF，覆盖嵌入文字、扫描位图和空白页。 */
internal fun mixedCoursePdf(blank: Boolean = false, word: String? = "Matrix"): ByteArray {
    fun stream(graphics: String, attributes: String = ""): String =
        "<< $attributes /Length ${graphics.length} >>\nstream\n${graphics}endstream"

    val raster = buildString {
        repeat(40) { y ->
            repeat(80) { x ->
                val ink = when (y) {
                    in 6..8 -> x in 9..43
                    in 13..14 -> x in 9..66
                    in 18..21 -> x in 9..61
                    in 27..28 -> x in 9..55
                    in 33..34 -> x in 9..35
                    else -> false
                }
                append(if (ink) "28" else "FA")
            }
            append('\n')
        }
        append(">\n")
    }
    val objects = listOf(
        "<< /Type /Catalog /Pages 2 0 R >>",
        "<< /Type /Pages /Count 2 /Kids [3 0 R 4 0 R] >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 320 160] " +
            "/Resources << /Font << /F1 7 0 R >> /XObject << /Scan 8 0 R >> >> /Contents 5 0 R >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 320 160] /Resources << /XObject << /Scan 8 0 R >> >> /Contents 6 0 R >>",
        stream(if (word == null) "q 320 0 0 160 0 0 cm /Scan Do Q\n" else "BT /F1 24 Tf 24 112 Td ($word) Tj ET\n"),
        stream(if (blank) "\n" else "q 320 0 0 160 0 0 cm /Scan Do Q\n"),
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        stream(raster, "/Type /XObject /Subtype /Image /Width 80 /Height 40 " +
            "/ColorSpace /DeviceGray /BitsPerComponent 8 /Filter /ASCIIHexDecode")
    )
    return buildString {
        append("%PDF-1.4\n")
        val offsets = objects.mapIndexed { index, body ->
            val offset = length
            append("${index + 1} 0 obj\n$body\nendobj\n")
            offset
        }
        val start = length
        val size = objects.size + 1
        append("xref\n0 $size\n0000000000 65535 f \n")
        offsets.forEach { append("${it.toString().padStart(10, '0')} 00000 n \n") }
        append("trailer\n<< /Size $size /Root 1 0 R >>\nstartxref\n$start\n%%EOF\n")
    }.toByteArray(Charsets.US_ASCII)
}
