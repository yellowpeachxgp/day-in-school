package cn.edu.haut.campus.feature.inbox.ui

import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import java.io.File
import java.io.FileDescriptor
import java.io.RandomAccessFile

/** 先解除空文件的目录链接，再把原件写入仅由打开的描述符持有的文件。 */
internal fun <T> withUnlinkedInboxPdf(cache: File, bytes: ByteArray, read: (FileDescriptor) -> T): T {
    require(bytes.size in 1..InboxIngestDecisions.MAX_ORIGINAL_BYTES) { "PDF 原件大小无效" }
    val emptyFile = File.createTempFile("inbox-original-", ".pdf", cache)
    var linked = true
    try {
        return RandomAccessFile(emptyFile, "rw").use { file ->
            check(emptyFile.delete()) { "无法解除空临时文件的目录链接" }
            linked = false
            file.write(bytes)
            file.seek(0)
            read(file.fd)
        }
    } finally {
        if (linked) emptyFile.delete()
    }
}
