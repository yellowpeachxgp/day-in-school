package cn.edu.haut.campus.feature.settings.root.backup

import android.net.Uri
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflictResolution

/** 备份中心用户动作面；passphrase 只在内存中传递，不进入 UiState、日志或 saved state。 */
interface BackupCenterUiAction {
    fun openExportWizard()
    fun closeExportWizard()
    fun exportBackup(target: Uri, passphrase: CharArray, selection: BackupSelection = BackupSelection.ALL)

    fun openRestoreWizard()
    fun closeRestoreWizard()
    fun inspectBackup(source: Uri, passphrase: CharArray)
    fun invalidateRestoreSource()
    fun setRestoreMode(version: Long, mode: RestoreMode)
    /** key 为空表示本版本全部冲突，只能在合并模式使用。 */
    fun setConflictResolution(version: Long, key: BackupRowKey?, resolution: BackupConflictResolution)
    fun restoreBackup(confirmed: RestoreWizardUiState)
    fun retryRestoreRefresh()

    fun openSyncConsent()
    fun closeSyncConsent()
    fun enableSyncWithNewKey(deviceLabel: String)
    fun enableSyncWithRecoveryKey(deviceLabel: String, recoveryKey: String)
    fun runSyncNow()
    fun disableSync()
    fun resetSyncStateForRekey()
    fun revokeSyncDevice(deviceId: String)
    fun resolveSyncConflict(conflictId: String, resolution: E2eeSyncConflictResolution)
}
