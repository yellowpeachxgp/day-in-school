package cn.edu.haut.campus.core.vault

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import java.io.File
import java.io.FileNotFoundException

enum class RestoreRefreshStep { SEARCH, REMINDERS, BOOKING_REMINDERS, WIDGETS }

data class BackupRefreshCheckpoint(
    val pending: Set<RestoreRefreshStep> = emptySet(),
    val commitUncertain: Boolean = false,
    // 只有此前已确认提交的预约提醒待办，才能在本次回执缺失时保留给用户重试。
    val priorBookingPending: Boolean = false
) {
    init {
        require(!priorBookingPending || (commitUncertain && RestoreRefreshStep.BOOKING_REMINDERS in pending)) {
            "预约提醒待办来源不完整"
        }
    }

    val recoverablePending: Set<RestoreRefreshStep>
        get() = if (commitUncertain && !priorBookingPending) pending - RestoreRefreshStep.BOOKING_REMINDERS else pending
}

/** 先写待办，再提交数据库。仅记录刷新项目和确认状态，不能据此重放导入或发起预约。 */
class BackupRefreshStore(context: Context, scope: SchoolAccountScope) {
    private val key = Digests.sha256Hex(
        "backup-refresh-v1", scope.schoolId.value, scope.accountId.value,
        scope.profileId.value, scope.campusId?.value.orEmpty()
    )
    private val file = AtomicFile(File(context.noBackupFilesDir, "backup-refresh-$key"))

    fun read(): BackupRefreshCheckpoint {
        val names = try {
            file.openRead().bufferedReader().use { it.readLines() }
        } catch (missing: FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return BackupRefreshCheckpoint()
        }
        val pending = RestoreRefreshStep.entries.filterTo(linkedSetOf()) { it.name in names }
        check((pending.isNotEmpty() || names == listOf(UNCONFIRMED)) && names.all { name ->
            name == UNCONFIRMED || name == PRIOR_BOOKING || RestoreRefreshStep.entries.any { step -> step.name == name }
        }) {
            "刷新进度不完整"
        }
        return BackupRefreshCheckpoint(pending, UNCONFIRMED in names, PRIOR_BOOKING in names)
    }

    fun save(checkpoint: BackupRefreshCheckpoint) {
        // 本机刷新全部完成也无法证明导入事务已提交。保留未知标记，直到明确提交或擦除档案。
        if (checkpoint.pending.isEmpty() && !checkpoint.commitUncertain) {
            clear()
            return
        }
        val names = buildList {
            addAll(checkpoint.pending.map { it.name })
            if (checkpoint.commitUncertain) add(UNCONFIRMED)
            if (checkpoint.priorBookingPending) add(PRIOR_BOOKING)
        }
        val output = file.startWrite()
        try {
            output.write(names.joinToString("\n").toByteArray())
            output.fd.sync()
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
        check(read() == checkpoint) { "未能保存刷新进度" }
    }

    fun clear() {
        file.delete()
        check(!file.baseFile.exists()) { "未能清除刷新进度" }
    }

    companion object {
        private const val UNCONFIRMED = "UNCONFIRMED"
        private const val PRIOR_BOOKING = "PRIOR_BOOKING"

        /** 每次装配档案时都注册，保证尚未打开设置页的冷启动也能续清。 */
        internal fun registerWipe(context: Context, repository: CampusRepository) {
            val store = BackupRefreshStore(context.applicationContext, repository.currentAccountScope)
            repository.profileDataWiper.registerBeforeWipeHook("backup_refresh") { store.clear() }
        }
    }
}
