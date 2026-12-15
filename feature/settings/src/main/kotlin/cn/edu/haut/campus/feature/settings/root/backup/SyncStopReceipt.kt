package cn.edu.haut.campus.feature.settings.root.backup

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.model.json.Digests
import java.io.File
import java.io.FileNotFoundException

/** 仅保存三个确认位，不存账号、设备标识、授权标识或响应内容。 */
data class SyncStopReceipt(
    val localStopped: Boolean,
    val consentWithdrawn: Boolean,
    val deviceRevoked: Boolean
) {
    val description: String get() = listOf(
        if (localStopped) "本机已停止同步，待上传队列已清空" else "本机停用待确认，请重试停用",
        if (consentWithdrawn) "云端授权已撤回" else "云端授权撤回待确认",
        if (deviceRevoked) "云端设备已撤销" else "云端设备撤销待确认"
    ).joinToString("。")
}

/** 放入既有按档案擦除的同步私有目录，回执不参与数据备份或跨设备复制。 */
internal class SyncStopReceiptStore(context: Context, profileId: String) {
    private val directory = File(context.applicationContext.filesDir, "e2ee-sync/" + Digests.sha256Hex(profileId))
    private val receipt = AtomicFile(File(directory, "settings-stop.v1"))

    fun read(): SyncStopReceipt? = synchronized(lock) {
        try {
            val bytes = receipt.readFully()
            require(bytes.size == 1 && bytes[0].toInt() in 0..7)
            val bits = bytes[0].toInt()
            SyncStopReceipt(bits and 1 != 0, bits and 2 != 0, bits and 4 != 0)
        } catch (_: FileNotFoundException) {
            null
        } catch (_: Exception) {
            SyncStopReceipt(false, false, false)
        }
    }

    fun save(value: SyncStopReceipt) = synchronized(lock) {
        check(directory.isDirectory || directory.mkdirs())
        val stream = receipt.startWrite()
        try {
            stream.write((if (value.localStopped) 1 else 0) + (if (value.consentWithdrawn) 2 else 0) +
                (if (value.deviceRevoked) 4 else 0))
            receipt.finishWrite(stream)
        } catch (error: Throwable) {
            receipt.failWrite(stream)
            throw error
        }
    }

    fun clear() = synchronized(lock) { receipt.delete() }

    private companion object { val lock = Any() }
}
