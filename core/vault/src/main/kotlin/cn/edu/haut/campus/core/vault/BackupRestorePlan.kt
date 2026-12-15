package cn.edu.haut.campus.core.vault

enum class RestoreRowDifference { NEW, SAME, CONFLICT, LOCAL_ONLY }

enum class RestoreRowAction { INSERT, UNCHANGED, RESET_LOCAL_FIELDS, UPDATE, KEEP, REMOVE, PENDING }

/** 只给界面可核对的行标识和附件大小，不传行内容、附件字节或口令。 */
data class RestoreRowPreview(
    val key: BackupRowKey,
    val difference: RestoreRowDifference,
    val localAttachmentBytes: Long? = null,
    val incomingAttachmentBytes: Long? = null,
    /** 目录中未写入备份、恢复时由本机重新生成的列名。不携带这些列的值。 */
    val generatedColumns: Set<String> = emptySet()
) {
    fun action(mode: RestoreMode, choice: BackupConflictResolution?): RestoreRowAction = when (difference) {
        RestoreRowDifference.NEW -> RestoreRowAction.INSERT
        RestoreRowDifference.SAME -> if (mode == RestoreMode.REPLACE && generatedColumns.isNotEmpty()) {
            RestoreRowAction.RESET_LOCAL_FIELDS
        } else RestoreRowAction.UNCHANGED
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
    val resetOnly = actions.values.count { it == RestoreRowAction.RESET_LOCAL_FIELDS }
    val resetColumns = rows.asSequence().filter {
        actions[it.key] == RestoreRowAction.RESET_LOCAL_FIELDS || actions[it.key] == RestoreRowAction.UPDATE
    }.flatMap { it.generatedColumns.asSequence() }.toSet()
    val kept = actions.values.count { it == RestoreRowAction.KEEP }
    val removed = actions.values.count { it == RestoreRowAction.REMOVE }
    val pending = actions.values.count { it == RestoreRowAction.PENDING }
    val removedAttachments = rows.filter { it.localAttachmentBytes != null && actions[it.key] == RestoreRowAction.REMOVE }
}
