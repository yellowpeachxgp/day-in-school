package cn.edu.haut.campus.feature.knowledge

import android.graphics.Color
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
        val bytes = twoPagePdf()
        val page = renderCourseMaterialOriginalPage(
            RuntimeEnvironment.getApplication(), bytes, pdf = true, pageIndex = 1
        )
        try {
            val pixel = page.getPixel(page.width / 2, page.height / 2)
            assertTrue(Color.blue(pixel) > 150 && Color.red(pixel) < 80)
            assertEquals(1800, page.width)
            assertEquals(900, page.height)
        } finally {
            page.recycle()
            bytes.fill(0)
        }
    }

    /** 合成两页纯色 PDF，第二页为蓝色，便于检验原件页索引。 */
    private fun twoPagePdf(): ByteArray {
        fun stream(rgb: String): String {
            val graphics = "$rgb rg\n0 0 320 160 re f\n"
            return "<< /Length ${graphics.length} >>\nstream\n${graphics}endstream"
        }
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Count 2 /Kids [3 0 R 4 0 R] >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 320 160] /Resources <<>> /Contents 5 0 R >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 320 160] /Resources <<>> /Contents 6 0 R >>",
            stream("1 0 0"),
            stream("0 0 1")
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
}
