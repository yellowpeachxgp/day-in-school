package cn.edu.haut.campus.core.textextract

import android.graphics.Color
import cn.edu.haut.campus.core.textextract.android.renderLocalPdfPage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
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
class AndroidPdfPageRendererTest {
    @Test
    fun rendersTheRequestedPageAndRespectsTheBitmapBudget() {
        val context = RuntimeEnvironment.getApplication()
        PDFBoxResourceLoader.init(context)
        val bytes = ByteArrayOutputStream().use { output ->
            PDDocument().use { pdf ->
                listOf(Color.RED, Color.BLUE).forEach { color ->
                    val page = PDPage(PDRectangle(320f, 160f))
                    pdf.addPage(page)
                    PDPageContentStream(pdf, page).use { content ->
                        content.setNonStrokingColor(Color.red(color), Color.green(color), Color.blue(color))
                        content.addRect(0f, 0f, 320f, 160f)
                        content.fill()
                    }
                }
                pdf.save(output)
            }
            output.toByteArray()
        }
        val page = renderLocalPdfPage(context, bytes, pageIndex = 1, maxSidePixels = 360)
        try {
            val pixel = page.getPixel(page.width / 2, page.height / 2)
            assertTrue(Color.blue(pixel) > 150 && Color.red(pixel) < 80)
            assertEquals(360, page.width)
            assertEquals(180, page.height)
        } finally {
            page.recycle()
            bytes.fill(0)
        }
    }
}
