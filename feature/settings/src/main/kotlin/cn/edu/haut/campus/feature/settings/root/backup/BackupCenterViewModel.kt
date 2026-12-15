package cn.edu.haut.campus.feature.settings.root.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupException
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.BackupService
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.RestorePreview
import cn.edu.haut.campus.core.vault.VaultBackupServiceRegistry
import cn.edu.haut.campus.core.vault.sync.E2eeSyncApiException
import cn.edu.haut.campus.core.vault.sync.E2eeSyncClient
import cn.edu.haut.campus.core.vault.sync.E2eeSyncClientFactory
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflict
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflictResolution
import cn.edu.haut.campus.core.vault.sync.E2eeSyncEnableMode
import cn.edu.haut.campus.core.vault.sync.E2eeSyncScheduler
import cn.edu.haut.campus.core.vault.sync.E2eeSyncUnsupportedException
import java.io.IOException
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 备份中心 ViewModel：只保存预览摘要；口令、输入流和 PreparedRestore 明文不进入 UiState。 */
class BackupCenterViewModel(
    private val appContext: Context,
    private val backupService: BackupService?,
    private val syncClient: E2eeSyncClient? = null,
    private val cloudSessionProvider: suspend () -> Boolean = { false },
    private val identityLabel: String = "本机档案",
    private val exportInSession: suspend (suspend () -> Int) -> Int? = { it() },
    private val syncWorkProfileId: String? = null,
    private val syncWorkGeneration: Long = -1L,
    private val stopInSession: suspend (suspend () -> SyncStopReceipt) -> SyncStopReceipt? = { it() },
    private val postRestoreHooks: suspend () -> Unit = {}
) : ViewModel(), BackupCenterUiAction {
    private val mutableUiState = MutableStateFlow(
        if (backupService == null) {
            BackupCenterUiState(matrix = SettingsUiMatrix.Unsupported, serviceAvailable = false, identityLabel = identityLabel)
        } else {
            BackupCenterUiState(identityLabel = identityLabel)
        }
    )
    val uiState: StateFlow<BackupCenterUiState> = mutableUiState.asStateFlow()

    private var preparedPreview: RestorePreview? = null

    private val receipts = syncWorkProfileId?.let { SyncStopReceiptStore(appContext, it) }
    private var syncJob: Job? = null
    private val stopPending: Boolean get() = mutableUiState.value.sync.let {
        it.stopping || it.stopReceipt?.localStopped == false
    }

    init {
        syncJob = viewModelScope.launch { refreshSyncStatus() }
    }

    override fun openExportWizard() {
        mutableUiState.update {
            it.copy(exportWizard = ExportWizardUiState(visible = true))
        }
    }

    override fun closeExportWizard() {
        mutableUiState.update {
            it.copy(exportWizard = ExportWizardUiState(visible = false))
        }
    }

    override fun exportBackup(target: Uri, passphrase: CharArray, selection: BackupSelection) {
        val service = backupService
        if (service == null || mutableUiState.value.exportWizard.running) {
            passphrase.fill('\u0000')
            return
        }
        val passCopy = passphrase.copyOf()
        passphrase.fill('\u0000')
        mutableUiState.update {
            it.copy(
                matrix = SettingsUiMatrix.Loading,
                exportWizard = it.exportWizard.copy(running = true, errorMessage = null, resultMessage = null)
            )
        }
        viewModelScope.launch {
            try {
                val entryCount = withContext(Dispatchers.IO) {
                    // 文件选择可能跨过切档或擦除。拿到原会话和擦除屏障后才能打开目标文件。
                    exportInSession {
                        appContext.contentResolver.openOutputStream(target, "w")?.use { out ->
                            service.export(service.scope, selection, passCopy, out).entryCount
                        } ?: throw IllegalStateException("无法打开备份保存位置")
                    } ?: throw IllegalStateException("档案状态已变更，请重新导出")
                }
                mutableUiState.update {
                    it.copy(
                        matrix = SettingsUiMatrix.Content,
                        exportWizard = it.exportWizard.copy(
                            running = false,
                            targetLabel = displayName(target),
                            resultMessage = "已加密导出 " + entryCount + " 个条目"
                        )
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                mutableUiState.update {
                    it.copy(
                        matrix = SettingsUiMatrix.error(retryable = true, message = "导出失败"),
                        exportWizard = it.exportWizard.copy(running = false, errorMessage = userSafeMessage(error, "导出备份失败"))
                    )
                }
            } finally {
                passCopy.fill('\u0000')
            }
        }
    }

    override fun openRestoreWizard() {
        mutableUiState.update {
            it.copy(restoreWizard = RestoreWizardUiState(visible = true))
        }
    }

    override fun closeRestoreWizard() {
        discardPreparedPreview()
        mutableUiState.update {
            it.copy(restoreWizard = RestoreWizardUiState(visible = false))
        }
    }

    override fun inspectBackup(source: Uri, passphrase: CharArray) {
        val service = backupService ?: return
        val passCopy = passphrase.copyOf()
        passphrase.fill('\u0000')
        mutableUiState.update {
            it.copy(
                matrix = SettingsUiMatrix.Loading,
                restoreWizard = it.restoreWizard.copy(
                    running = true,
                    fileLabel = displayName(source),
                    errorMessage = null,
                    resultMessage = null,
                    preview = null
                )
            )
        }
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(source)?.use { input ->
                        service.inspect(input, passCopy)
                    } ?: throw IllegalStateException("无法读取备份文件")
                }
                discardPreparedPreview()
                preparedPreview = preview
                mutableUiState.update {
                    it.copy(
                        matrix = SettingsUiMatrix.Content,
                        restoreWizard = it.restoreWizard.copy(
                            running = false,
                            preview = preview.toSummary(),
                            errorMessage = null
                        )
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                discardPreparedPreview()
                mutableUiState.update {
                    it.copy(
                        matrix = SettingsUiMatrix.error(retryable = true, message = "检查备份失败"),
                        restoreWizard = it.restoreWizard.copy(
                            running = false,
                            preview = null,
                            errorMessage = userSafeMessage(error, "检查备份失败")
                        )
                    )
                }
            } finally {
                passCopy.fill('\u0000')
            }
        }
    }

    override fun setRestoreMode(mode: RestoreMode) {
        mutableUiState.update {
            it.copy(restoreWizard = it.restoreWizard.copy(mode = mode, errorMessage = null))
        }
    }

    override fun setConflictResolution(key: BackupRowKey, resolution: BackupConflictResolution) {
        mutableUiState.update {
            val next = it.restoreWizard.resolutions + (key to resolution)
            it.copy(restoreWizard = it.restoreWizard.copy(resolutions = next))
        }
    }

    override fun restoreBackup() {
        val service = backupService ?: return
        val preview = preparedPreview
        val wizard = mutableUiState.value.restoreWizard
        if (preview == null || wizard.preview == null || wizard.running) return
        mutableUiState.update {
            it.copy(
                matrix = SettingsUiMatrix.Loading,
                restoreWizard = it.restoreWizard.copy(running = true, errorMessage = null, resultMessage = null)
            )
        }
        viewModelScope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    service.restore(preview, wizard.mode, wizard.resolutions)
                }
                discardPreparedPreview()
                withContext(Dispatchers.IO) {
                    runCatching { postRestoreHooks() }
                }
                mutableUiState.update {
                    it.copy(
                        matrix = SettingsUiMatrix.Content,
                        restoreWizard = it.restoreWizard.copy(
                            running = false,
                            preview = null,
                            resultMessage = "恢复完成：新增 " + report.insertedRows +
                                "，更新 " + report.updatedRows +
                                "，保留 " + report.keptExistingRows +
                                "，移除 " + report.removedRows
                        )
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                mutableUiState.update {
                    it.copy(
                        matrix = SettingsUiMatrix.error(retryable = true, message = "恢复失败"),
                        restoreWizard = it.restoreWizard.copy(
                            running = false,
                            errorMessage = userSafeMessage(error, "恢复备份失败，未发生部分写入")
                        )
                    )
                }
            }
        }
    }

    override fun openSyncConsent() {
        if (stopPending || !mutableUiState.value.sync.serviceAvailable) return
        mutableUiState.update {
            it.copy(sync = it.sync.copy(consentDialog = it.sync.consentDialog.copy(visible = true, errorMessage = null)))
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch { refreshSyncStatus() }
    }

    override fun closeSyncConsent() {
        mutableUiState.update {
            it.copy(sync = it.sync.copy(consentDialog = E2eeSyncConsentDialogUiState(visible = false)))
        }
    }

    override fun enableSyncWithNewKey(deviceLabel: String) {
        enableSync(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, deviceLabel, null)
    }

    override fun enableSyncWithRecoveryKey(deviceLabel: String, recoveryKey: String) {
        enableSync(E2eeSyncEnableMode.JOIN_EXISTING_SYNC_SPACE, deviceLabel, recoveryKey)
    }

    private fun enableSync(mode: E2eeSyncEnableMode, deviceLabel: String, recoveryKey: String?) {
        if (stopPending) return
        val client = syncClient ?: return
        mutableUiState.update {
            it.copy(sync = it.sync.copy(consentDialog = it.sync.consentDialog.copy(running = true, errorMessage = null)))
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                val result = client.enable(mode, deviceLabel, recoveryKey)
                currentCoroutineContext().ensureActive()
                if (receipts != null) withContext(Dispatchers.IO) { receipts.clear() }
                mutableUiState.update { it.copy(sync = it.sync.copy(stopReceipt = null)) }
                refreshSyncStatus()
                currentCoroutineContext().ensureActive()
                syncWorkProfileId?.takeIf { syncWorkGeneration > 0L }?.let { profileId ->
                    E2eeSyncScheduler.schedulePeriodicEnabled(appContext, profileId, syncWorkGeneration)
                    E2eeSyncScheduler.enqueueImmediate(appContext, profileId, syncWorkGeneration)
                }
                mutableUiState.update {
                    it.copy(
                        sync = it.sync.copy(
                            consentDialog = if (result.recoveryKeyForUserCopy == null) {
                                E2eeSyncConsentDialogUiState(visible = false)
                            } else {
                                it.sync.consentDialog.copy(
                                    running = false,
                                    generatedRecoveryKey = result.recoveryKeyForUserCopy,
                                    errorMessage = null
                                )
                            }
                        )
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                currentCoroutineContext().ensureActive()
                val unsupported = isSyncUnsupportedError(error)
                mutableUiState.update {
                    it.copy(
                        sync = it.sync.copy(
                            matrix = syncMatrixForError(error),
                            serviceAvailable = if (unsupported) false else it.sync.serviceAvailable,
                            lastErrorMessage = if (unsupported) syncUserSafeMessage(error) else it.sync.lastErrorMessage,
                            consentDialog = it.sync.consentDialog.copy(
                                running = false,
                                errorMessage = syncUserSafeMessage(error)
                            )
                        )
                    )
                }
            }
        }
    }

    override fun runSyncNow() {
        val sync = mutableUiState.value.sync
        if (stopPending || !sync.enabled || !sync.serviceAvailable || sync.running) return
        val client = syncClient ?: return
        mutableUiState.update {
            it.copy(sync = it.sync.copy(running = true, matrix = SettingsUiMatrix.Loading, lastErrorMessage = null))
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                client.runOnce()
                refreshSyncStatus()
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                currentCoroutineContext().ensureActive()
                val unsupported = isSyncUnsupportedError(error)
                mutableUiState.update {
                    it.copy(
                        sync = it.sync.copy(
                            running = false,
                            matrix = syncMatrixForError(error),
                            serviceAvailable = if (unsupported) false else it.sync.serviceAvailable,
                            lastErrorMessage = syncUserSafeMessage(error)
                        )
                    )
                }
            }
        }
    }

    override fun disableSync() {
        val state = mutableUiState.value.sync
        if (state.stopping || (!state.enabled && !state.localStateUnknown && !stopPending)) return
        val pending = SyncStopReceipt(false, false, false)
        mutableUiState.update {
            it.copy(sync = it.sync.copy(stopping = true, running = true, lastErrorMessage = null,
                consentDialog = E2eeSyncConsentDialogUiState(), stopReceipt = pending))
        }
        val previous = syncJob
        previous?.cancel()
        cancelScheduledSync()
        syncJob = viewModelScope.launch {
            val result = try {
                // 离开设置页也要收尾，实际写入仍必须属于原会话且不能跨过擦除。
                withContext(NonCancellable) {
                    previous?.join()
                    stopInSession {
                        runCatching { receipts?.save(pending) }
                        val report = runCatching { syncClient?.disableAndWithdraw() }.getOrNull()
                        val actual = runCatching { syncClient?.status() }.getOrNull()
                        val receipt = SyncStopReceipt(
                            localStopped = actual != null && !actual.enabled && !actual.cursorPresent &&
                                actual.pendingWriteCount == 0 && actual.deviceId == null && actual.consentId == null,
                            consentWithdrawn = report?.consentWithdrawn == true,
                            deviceRevoked = report?.deviceRevoked == true
                        )
                        runCatching { receipts?.save(receipt) }
                        receipt
                    } ?: pending
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                pending
            } finally {
                cancelScheduledSync()
            }
            mutableUiState.update {
                it.copy(sync = it.sync.copy(
                    stopping = false, running = false, localStateUnknown = !result.localStopped,
                    enabled = !result.localStopped && state.enabled,
                    matrix = when {
                        !it.sync.serviceAvailable -> SettingsUiMatrix.Unsupported
                        result.localStopped -> SettingsUiMatrix.Empty
                        else -> SettingsUiMatrix.error(true, "本机停用待确认")
                    },
                    deviceIdShort = null, devices = emptyList(), conflicts = emptyList(),
                    pendingWriteCount = if (result.localStopped) 0 else state.pendingWriteCount,
                    stopReceipt = result
                ))
            }
        }
    }

    private fun cancelScheduledSync() {
        syncWorkProfileId?.takeIf { syncWorkGeneration > 0 }?.let {
            E2eeSyncScheduler.cancel(appContext, it, syncWorkGeneration)
        }
    }

    override fun resetSyncStateForRekey() {
        if (stopPending) return
        val client = syncClient ?: return
        mutableUiState.update { it.copy(sync = it.sync.copy(running = true, lastErrorMessage = null)) }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            client.wipeLocalOnly()
            syncWorkProfileId?.takeIf { syncWorkGeneration > 0L }?.let { profileId ->
                E2eeSyncScheduler.cancel(appContext, profileId, syncWorkGeneration)
            }
            refreshSyncStatus()
        }
    }

    override fun revokeSyncDevice(deviceId: String) {
        if (stopPending) return
        val client = syncClient ?: return
        mutableUiState.update { it.copy(sync = it.sync.copy(running = true, lastErrorMessage = null)) }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                client.revokeDevice(deviceId)
                refreshSyncStatus()
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                currentCoroutineContext().ensureActive()
                val unsupported = isSyncUnsupportedError(error)
                mutableUiState.update {
                    it.copy(
                        sync = it.sync.copy(
                            running = false,
                            matrix = syncMatrixForError(error),
                            serviceAvailable = if (unsupported) false else it.sync.serviceAvailable,
                            lastErrorMessage = syncUserSafeMessage(error)
                        )
                    )
                }
            }
        }
    }

    override fun resolveSyncConflict(conflictId: String, resolution: E2eeSyncConflictResolution) {
        if (stopPending || !mutableUiState.value.sync.enabled || !mutableUiState.value.sync.serviceAvailable) return
        val client = syncClient ?: return
        mutableUiState.update { it.copy(sync = it.sync.copy(running = true, lastErrorMessage = null)) }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                client.resolveConflict(conflictId, resolution)
                refreshSyncStatus()
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                currentCoroutineContext().ensureActive()
                val unsupported = isSyncUnsupportedError(error)
                mutableUiState.update {
                    it.copy(
                        sync = it.sync.copy(
                            running = false,
                            matrix = syncMatrixForError(error),
                            serviceAvailable = if (unsupported) false else it.sync.serviceAvailable,
                            lastErrorMessage = syncUserSafeMessage(error)
                        )
                    )
                }
            }
        }
    }

    private suspend fun refreshSyncStatus() {
        currentCoroutineContext().ensureActive()
        val receipt = if (receipts == null) mutableUiState.value.sync.stopReceipt else withContext(Dispatchers.IO) { receipts.read() }
        val client = syncClient
        if (client == null) {
            mutableUiState.update {
                it.copy(sync = E2eeSyncPanelUiState(matrix = SettingsUiMatrix.Unsupported, serviceAvailable = false,
                    localStateUnknown = syncWorkProfileId != null, stopReceipt = receipt))
            }
            return
        }
        val status = runCatching { client.status() }.getOrNull()
        currentCoroutineContext().ensureActive()
        // 先公布本机状态，设备列表查询即使挂起也不能挡住停用。
        mutableUiState.update {
            it.copy(sync = it.sync.copy(enabled = status?.enabled == true, localStateUnknown = status == null,
                stopReceipt = receipt?.takeUnless { row -> row.localStopped && status?.enabled == true }))
        }
        val hasCloudSession = runCatching { cloudSessionProvider() }.getOrDefault(false)
        var matrix = when {
            status == null -> SettingsUiMatrix.error(retryable = true, message = "读取同步状态失败")
            !hasCloudSession -> SettingsUiMatrix.NeedsLogin
            !status.enabled -> SettingsUiMatrix.Empty
            status.conflicts.isNotEmpty() || status.pendingWriteCount > 0 -> SettingsUiMatrix.Partial
            else -> SettingsUiMatrix.Content
        }
        var deviceListError: Throwable? = null
        val devices = if (hasCloudSession) {
            val result = runCatching { client.listDevices() }
            deviceListError = result.exceptionOrNull()
            result.getOrDefault(emptyList()).map { device ->
                E2eeSyncDeviceSummary(
                    deviceId = device.deviceId,
                    deviceIdShort = device.deviceId.take(8),
                    label = device.deviceLabel,
                    status = device.status,
                    currentDevice = device.deviceId == status?.deviceId,
                    lastSeenAt = device.lastSeenAt
                )
            }
        } else {
            emptyList()
        }
        currentCoroutineContext().ensureActive()
        val conflicts = status?.conflicts.orEmpty()
        val summaries = if (conflicts.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            conflicts.map(::toConflictSummary)
        }
        val unsupported = deviceListError != null && isSyncUnsupportedError(deviceListError)
        deviceListError?.let { error ->
            matrix = syncMatrixForError(error)
        }
        mutableUiState.update {
            it.copy(
                sync = it.sync.copy(
                    matrix = matrix,
                    serviceAvailable = !unsupported,
                    enabled = status?.enabled == true,
                    deviceIdShort = status?.deviceId?.take(8),
                    syncSpaceIdShort = status?.syncSpaceId?.take(8),
                    pendingWriteCount = status?.pendingWriteCount ?: 0,
                    lastRunSummary = status?.let { syncRunLabel(it.lastRunAtEpochMs, it.lastRunSummary) },
                    lastErrorMessage = deviceListError?.let(::syncUserSafeMessage),
                    running = false,
                    conflicts = summaries,
                    devices = devices,
                    consentDialog = if (unsupported && it.sync.consentDialog.generatedRecoveryKey == null) {
                        E2eeSyncConsentDialogUiState(visible = false)
                    } else {
                        it.sync.consentDialog
                    }
                )
            )
        }
    }

    private fun toConflictSummary(conflict: E2eeSyncConflict): E2eeSyncConflictSummary = E2eeSyncConflictSummary(
        id = conflict.id,
        table = conflict.table,
        rowKey = conflictRowLabel(conflict.table, conflict.rowKey),
        kind = conflict.kind,
        reason = conflictTitle(conflict.kind),
        localExcerpt = conflictExcerpt(conflict.table, conflict.localPayloadJson),
        remoteExcerpt = conflictExcerpt(conflict.table, conflict.remotePayloadJson),
        remoteDeletion = conflict.remoteDeletion,
        localDeletion = conflict.localDeletion
    )

    private fun isSyncUnsupportedError(error: Throwable): Boolean =
        error is E2eeSyncUnsupportedException ||
            (error as? E2eeSyncApiException)?.isFeatureUnsupported == true

    private fun syncMatrixForError(error: Throwable): SettingsUiMatrix {
        if (isSyncUnsupportedError(error)) return SettingsUiMatrix.Unsupported
        val api = error as? E2eeSyncApiException
        return when {
            api?.errorCode in setOf("CLOUD_AUTH_REQUIRED", "UNAUTHORIZED", "INVALID_TOKEN") -> SettingsUiMatrix.NeedsLogin
            api?.errorCode == "SYNC_CONSENT_REQUIRED" -> SettingsUiMatrix.NeedsPermission
            api?.errorCode == "SYNC_CURSOR_EXPIRED" || api?.errorCode == "SYNC_CURSOR_INVALID" -> SettingsUiMatrix.Stale
            error is IOException -> SettingsUiMatrix.Offline
            else -> SettingsUiMatrix.error(retryable = true, message = "同步失败")
        }
    }

    private fun syncUserSafeMessage(error: Throwable): String {
        if (isSyncUnsupportedError(error)) return "当前云端暂未启用端到端同步"
        val api = error as? E2eeSyncApiException
        return when {
            api?.errorCode == "SYNC_CONSENT_REQUIRED" -> "需要重新确认 E2EE_CLOUD_SYNC 同意"
            api?.errorCode == "SYNC_DEVICE_REVOKED" -> "本机同步设备已被撤销，请检查设备列表"
            api != null -> "云端同步失败（" + api.errorCode + "）"
            error is IOException -> "当前网络不可用，同步将稍后重试"
            else -> "同步失败，请重试"
        }
    }

    private fun discardPreparedPreview() {
        preparedPreview?.discardSensitiveMaterial()
        preparedPreview = null
    }

    private fun displayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun userSafeMessage(error: Throwable, fallback: String): String =
        when (error) {
            is BackupException -> error.message ?: fallback
            else -> fallback + "，请重试"
        }

    private fun RestorePreview.toSummary(): RestorePreviewSummary = RestorePreviewSummary(
        formatVersion = manifest.formatVersion,
        schemaVersion = manifest.schemaVersion,
        entryCount = manifest.entryCount,
        insertCount = insertCount,
        unchangedCount = unchangedCount,
        removableCount = removableCount,
        conflicts = conflicts,
        tables = tablePreviews.map { table ->
            BackupTableSummary(
                table = table.table,
                incomingRows = table.incomingRows,
                unchangedRows = table.unchangedRows,
                newRows = table.newRows,
                conflictRows = table.conflictRows,
                removableRowsInReplace = table.removableRowsInReplace
            )
        }
    )

    companion object {
        fun factory(context: Context, repository: CampusRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val sessions = AccountSessionCoordinator.getInstance(context)
                val generation = repository.sessionGeneration ?: -1L
                val wipeGeneration = repository.profileDataWiper.wipeState.value.generation
                BackupCenterViewModel(
                    appContext = context.applicationContext,
                    backupService = VaultBackupServiceRegistry.forProfile(repository.profileId),
                    syncClient = E2eeSyncClientFactory.create(context.applicationContext, repository),
                    cloudSessionProvider = { repository.cloudIdentityRepository.snapshotCloudIdentitySession() != null },
                    syncWorkProfileId = repository.profileId,
                    syncWorkGeneration = generation,
                    identityLabel = listOfNotNull(repository.school.displayName,
                        sessions.currentSnapshot()?.takeIf { it.repository === repository }?.label).joinToString(" · "),
                    exportInSession = { export ->
                        sessions.withActiveSession(repository.profileId, generation) { active ->
                            if (active.repository !== repository) return@withActiveSession null
                            repository.profileDataWiper.withProfileDataAccess(wipeGeneration, false, export)
                        }
                    },
                    stopInSession = { stop ->
                        withContext(Dispatchers.IO) {
                            sessions.withActiveSession(repository.profileId, generation) { active ->
                                if (active.repository !== repository) return@withActiveSession null
                                repository.profileDataWiper.withProfileDataAccess(wipeGeneration, false, stop)
                            }
                        }
                    },
                    postRestoreHooks = {
                        runCatching { repository.libraryBookingExecutionEngine.rescheduleActiveLocalBookingPlans() }
                        runCatching {
                            ReminderCoordinator.getInstance(context).reconcileNow(
                                reason = "BACKUP_RESTORE",
                                forceRescheduleAlarms = true
                            )
                        }
                        WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
                    }
                )
            }
        }
    }
}
