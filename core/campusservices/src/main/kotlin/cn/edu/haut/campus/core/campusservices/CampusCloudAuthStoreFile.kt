package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

/** 由调用方持有授权缓存锁，临时文件同步落盘后再替换原件。 */
internal fun writeCampusAuthStoreLocked(targetFile: File, root: JSONObject) {
    val parentDir = targetFile.parentFile
    if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
        throw java.io.IOException("无法创建授权确认存储目录: ${parentDir.absolutePath}")
    }
    val tmpFile = java.io.File(targetFile.parentFile, "${targetFile.name}.tmp")
    val bytes = root.toString().toByteArray(StandardCharsets.UTF_8)
    java.io.FileOutputStream(tmpFile).use { fos ->
        fos.write(bytes)
        fos.flush()
        fos.fd.sync()
    }
    try {
        java.nio.file.Files.move(
            tmpFile.toPath(),
            targetFile.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            java.nio.file.StandardCopyOption.ATOMIC_MOVE
        )
    } catch (_: Exception) {
        if (!tmpFile.renameTo(targetFile)) {
            throw java.io.IOException("原子重命名授权确认存储文件失败: ${targetFile.absolutePath}")
        }
    }
}
