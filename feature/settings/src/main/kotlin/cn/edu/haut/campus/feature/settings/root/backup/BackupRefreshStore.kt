package cn.edu.haut.campus.feature.settings.root.backup

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import java.io.File
import java.io.FileNotFoundException

/** 仅记录已提交后待刷新的项目名。没有文件引用、行内容、口令、预约参数或可重放的导入指令。 */
internal class BackupRefreshStore(context: Context, scope: SchoolAccountScope) {
    private val key = Digests.sha256Hex(
        "backup-refresh-v1", scope.schoolId.value, scope.accountId.value,
        scope.profileId.value, scope.campusId?.value.orEmpty()
    )
    private val file = AtomicFile(File(context.noBackupFilesDir, "backup-refresh-$key"))

    fun read(): Set<RestoreRefreshStep> {
        val names = try {
            file.openRead().bufferedReader().use { it.readLines() }
        } catch (_: FileNotFoundException) {
            return emptySet()
        }
        return RestoreRefreshStep.entries.filterTo(linkedSetOf()) { it.name in names }
    }

    fun save(pending: Set<RestoreRefreshStep>) {
        if (pending.isEmpty()) {
            clear()
            return
        }
        val output = file.startWrite()
        try {
            output.write(pending.joinToString("\n") { it.name }.toByteArray())
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
        check(read() == pending) { "未能保存刷新进度" }
    }

    fun clear() {
        file.delete()
        check(!file.baseFile.exists()) { "未能清除刷新进度" }
    }
}
