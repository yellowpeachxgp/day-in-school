package cn.edu.haut.campus.feature.knowledge

import android.graphics.Color
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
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
    fun opensTheRequestedPdfPageAndRemovesTheScratchFile() {
        val context = RuntimeEnvironment.getApplication()
        val before = context.cacheDir.list().orEmpty().filter { it.startsWith("knowledge-review-") }.toSet()
        val bytes = ByteArrayOutputStream().use { output ->
            val pdf = PdfDocument()
            try {
                listOf(Color.RED, Color.BLUE).forEachIndexed { i, color ->
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(320, 160, i + 1).create())
                    page.canvas.drawColor(color)
                    pdf.finishPage(page)
                }
                pdf.writeTo(output)
            } finally {
                pdf.close()
            }
            output.toByteArray()
        }
        val page = renderCourseMaterialOriginalPage(context, bytes, pdf = true, pageIndex = 1)
        try {
            val pixel = page.getPixel(page.width / 2, page.height / 2)
            assertTrue(Color.blue(pixel) > 150 && Color.red(pixel) < 80)
            assertEquals(before, context.cacheDir.list().orEmpty().filter { it.startsWith("knowledge-review-") }.toSet())
        } finally {
            page.recycle()
            bytes.fill(0)
        }
    }
}
