package cn.edu.haut.campus.core.vault

enum class RestoreRowDifference { NEW, SAME, CONFLICT, LOCAL_ONLY }

enum class RestoreRowAction { INSERT, UNCHANGED, UPDATE, KEEP, REMOVE, PENDING }

/** 只给界面可核对的行标识和附件大小，不传行内容、附件字节或口令。 */
data class RestoreRowPreview(
    val key: BackupRowKey,
    val difference: RestoreRowDifference,
    val localAttachmentBytes: Long? = null,
    val incomingAttachmentBytes: Long? = null
) {
    fun action(mode: RestoreMode, choice: BackupConflictResolution?): RestoreRowAction = when (difference) {
        RestoreRowDifference.NEW -> RestoreRowAction.INSERT
        RestoreRowDifference.SAME -> RestoreRowAction.UNCHANGED
        RestoreRowDifference.LOCAL_ONLY ->
            if (mode == RestoreMode.REPLACE) RestoreRowAction.REMOVE else RestoreRowAction.KEEP
        RestoreRowDifference.CONFLICT -> when {
            mode == RestoreMode.REPLACE || choice == BackupConflictResolution.USE_BACKUP -> RestoreRowAction.UPDATE
            choice == BackupConflictResolution.KEEP_EXISTING -> RestoreRowAction.KEEP
            else -> RestoreRowAction.PENDING
        }
    }
}

/** 预演、确认与事务执行使用同一套行决策。本机独有行在合并时也计入保留数。 */
class BackupRestorePlan(
    rows: List<RestoreRowPreview>,
    val mode: RestoreMode,
    resolutions: Map<BackupRowKey, BackupConflictResolution>
) {
    val actions = rows.associate { it.key to it.action(mode, resolutions[it.key]) }
    val inserted = actions.values.count { it == RestoreRowAction.INSERT }
    val updated = actions.values.count { it == RestoreRowAction.UPDATE }
    val unchanged = actions.values.count { it == RestoreRowAction.UNCHANGED }
    val kept = actions.values.count { it == RestoreRowAction.KEEP }
    val removed = actions.values.count { it == RestoreRowAction.REMOVE }
    val pending = actions.values.count { it == RestoreRowAction.PENDING }
    val removedAttachments = rows.filter { it.localAttachmentBytes != null && actions[it.key] == RestoreRowAction.REMOVE }
}
