package cn.edu.haut.campus.feature.inbox

import android.content.ClipData
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SharedContentAccessTest {
    private val uri = Uri.parse("content://cn.edu.haut.campus.synthetic/notice")
    private var granted = true
    private val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun checkUriPermission(value: Uri, pid: Int, uid: Int, modeFlags: Int): Int =
            if (granted && value == uri && modeFlags == Intent.FLAG_GRANT_READ_URI_PERMISSION) {
                PackageManager.PERMISSION_GRANTED
            } else {
                PackageManager.PERMISSION_DENIED
            }
    }
    private val bytes = "%PDF-1.4\n合成分享\n%%EOF\n".toByteArray()

    @Test
    fun requiresAnExactContentGrantFromTheShare() {
        assertTrue(SharedContentAccess(context, share(), uri).canRead())
        assertFalse(SharedContentAccess(context, share().setFlags(0), uri).canRead())
        assertFalse(SharedContentAccess(context, share().apply { clipData = null }, uri).canRead())
        assertFalse(SharedContentAccess(context, share(), Uri.parse("file:///synthetic.pdf")).canRead())
        granted = false
        assertFalse(SharedContentAccess(context, share(), uri).canRead())
    }

    @Test
    fun closesTheStreamAndDiscardsBytesWhenGrantIsRevokedDuringRead() = runBlocking {
        var closed = false
        val stream = object : ByteArrayInputStream(bytes) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                granted = false
                return super.read(buffer, offset, length)
            }

            override fun close() {
                closed = true
                super.close()
            }
        }
        shadowOf(context.contentResolver).registerInputStream(uri, stream)
        val access = SharedContentAccess(context, share(), uri)
        assertNull(access.read("application/pdf", access::canRead))
        assertTrue(closed)

        granted = true
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(bytes))
        val document = checkNotNull(access.read("application/pdf", access::canRead))
        assertEquals("application/pdf", document.mimeType)
        assertTrue(bytes.contentEquals(document.bytes))
    }

    private fun share() = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("合成分享", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
