package cn.edu.haut.campus.feature.inbox.ui

import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UnlinkedInboxPdfTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun descriptorIsClosedIfRendererFailsAndOversizeNeverOpensAFile() {
        val cache = temporaryFolder.newFolder()
        var rendererFd: FileDescriptor? = null
        assertThrows(IllegalStateException::class.java) {
            withUnlinkedInboxPdf(cache, syntheticPdf) { fd ->
                rendererFd = fd
                assertTrue(fd.valid())
                assertTrue(cache.list().orEmpty().isEmpty())
                error("合成渲染失败")
            }
        }
        assertNotNull(rendererFd)
        assertFalse(rendererFd!!.valid())
        assertThrows(IllegalArgumentException::class.java) {
            withUnlinkedInboxPdf(cache, ByteArray(InboxIngestDecisions.MAX_ORIGINAL_BYTES + 1)) {
                error("超限文件不得打开描述符")
            }
        }
        assertTrue(cache.list().orEmpty().isEmpty())
    }

    @Test
    fun killingReaderAfterWritingCannotLeaveANamedPdf() {
        val cache = temporaryFolder.newFolder()
        val readiness = temporaryFolder.newFile()
        val classpath = listOf(PdfReaderProcess::class.java, UnlinkedInboxPdfTest::class.java, Unit::class.java)
            .map { File(it.protectionDomain.codeSource.location.toURI()).path }
            .plus(File(Class.forName("cn.edu.haut.campus.feature.inbox.ui.UnlinkedInboxPdfKt")
                .protectionDomain.codeSource.location.toURI()).path)
            .distinct()
            .joinToString(File.pathSeparator)
        val reader = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/java").path,
            "-cp", classpath, PdfReaderProcess::class.java.name, cache.path, readiness.path
        ).start()

        try {
            repeat(200) {
                if (readiness.length() == 0L && reader.isAlive) Thread.sleep(25)
            }
            assertTrue("子进程读回了仅凭描述符可访问的合成 PDF", reader.isAlive)
            assertEquals("可读", readiness.readText())
            assertTrue("持有描述符时目录为空", cache.list().orEmpty().isEmpty())
        } finally {
            reader.destroyForcibly()
            assertTrue("子进程退出", reader.waitFor(5, TimeUnit.SECONDS))
        }
        assertTrue("子进程退出后目录仍为空", cache.list().orEmpty().isEmpty())
    }
}

object PdfReaderProcess {
    @JvmStatic
    fun main(args: Array<String>) {
        val cache = File(args[0])
        withUnlinkedInboxPdf(cache, syntheticPdf) { fd ->
            FileInputStream(fd).use { input ->
                check(input.readBytes().contentEquals(syntheticPdf))
                check(cache.list().orEmpty().isEmpty())
                File(args[1]).writeText("可读")
                Thread.sleep(TimeUnit.MINUTES.toMillis(1))
            }
        }
    }
}

private val syntheticPdf = "%PDF-1.4\n合成 PDF 原件\n%%EOF\n".toByteArray()
