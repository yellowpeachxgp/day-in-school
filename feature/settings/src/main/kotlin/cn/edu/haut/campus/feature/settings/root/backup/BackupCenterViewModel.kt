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
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.ReminderSchedulerState
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupException
import cn.edu.haut.campus.core.vault.BackupIdentityMismatchException
import cn.edu.haut.campus.core.vault.BackupRefreshCheckpoint
import cn.edu.haut.campus.core.vault.BackupRefreshStore
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.BackupService
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.RestoreRefreshStep
import cn.edu.haut.campus.core.vault.RestorePreview
import cn.edu.haut.campus.core.vault.RestoreRowAction
import cn.edu.haut.campus.core.vault.VaultBackupServiceRegistry
import cn.edu.haut.campus.core.vault.sync.E2eeSyncApiException
import cn.edu.haut.campus.core.vault.sync.E2eeSyncClient
import cn.edu.haut.campus.core.vault.sync.E2eeSyncClientFactory
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflict
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflictResolution
import cn.edu.haut.campus.core.vault.sync.E2eeSyncEnableMode
import cn.edu.haut.campus.core.vault.sync.E2eeSyncScheduler
import cn.edu.haut.campus.core.vault.sync.E2eeSyncUnsupportedException
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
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
    private val syncWorkProfileId: String? = null,
    private val syncWorkGeneration: Long = -1L,
    private val restoreDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val stopInSession: suspend (suspend () -> SyncStopReceipt) -> SyncStopReceipt? = { it() },
    private val identityLabel: String = "本机档案",
    private val exportInSession: suspend (suspend () -> Int) -> Int? = { it() },
    private val postRestoreHooks: suspend (RestoreRefreshStep) -> Unit = {}
) : ViewModel(), BackupCenterUiAction {
    private val mutableUiState = MutableStateFlow(
        if (backupService == null) {
            BackupCenterUiState(matrix = SettingsUiMatrix.Unsupported, serviceAvailable = false, identityLabel = identityLabel)
        } else {
            BackupCenterUiState(identityLabel = identityLabel)
        }
    )
    val uiState: StateFlow<BackupCenterUiState> = mutableUiState.asStateFlow()

    private class PreparedRestore(
        val source: Uri,
        val preview: RestorePreview,
        val version: Long,
        val wipeGeneration: Long
    )

    private var prepared: PreparedRestore? = null
    private var previewVersion = 0L
    private val restoreSession = syncWorkProfileId?.let {
        AccountSessionCoordinator.getInstance(appContext).currentSnapshot()
    }

    private val refreshStore = backupService?.let { BackupRefreshStore(appContext, it.scope) }
    private var refreshGeneration = 0L

    private val receipts = syncWorkProfileId?.let { SyncStopReceiptStore(appContext, it) }
    private var syncJob: Job? = null
    private val stopPending: Boolean get() = mutableUiState.value.sync.let {
        it.stopping || it.stopReceipt?.localStopped == false
    }

    init {
        syncJob = viewModelScope.launch { refreshSyncStatus() }
    }

    // 冷启动时提醒和桌面已有独立初始化。回到备份中心后按档案补齐未确认的刷新。
    private val recovery = viewModelScope.launch {
        val service = backupService ?: return@launch
        val store = refreshStore ?: return@launch
        val checkpoint = try {
            refreshGeneration = currentWipeGeneration(service)
            withContext(restoreDispatcher) {
                withRestoreAccess(service, refreshGeneration) { store.read() }
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (error !is BackupIdentityMismatchException) {
                mutableUiState.update { it.copy(restoreRefresh = RestoreRefreshUiState(saved = false)) }
            }
            return@launch
        }
        if (checkpoint.pending.isNotEmpty() || checkpoint.commitUncertain) refreshPending(service, checkpoint)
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
        if (uiState.value.restoreWizard.visible || backupService == null) return
        updateWizard(RestoreWizardUiState(visible = true))
    }

    override fun closeRestoreWizard() {
        val wizard = uiState.value.restoreWizard
        if (wizard.running && wizard.preview != null) return
        discardPreparedPreview()
        updateWizard(RestoreWizardUiState())
    }

    override fun invalidateRestoreSource() {
        val wizard = uiState.value.restoreWizard
        if (!wizard.visible || wizard.running || wizard.preview == null) return
        discardPreparedPreview()
        updateWizard(RestoreWizardUiState(visible = true, fileLabel = wizard.fileLabel, sourceChanged = true))
    }

    override fun inspectBackup(source: Uri, passphrase: CharArray) {
        val service = backupService
        val wizard = uiState.value.restoreWizard
        if (service == null || !wizard.visible || wizard.resultMessage != null || (wizard.running && wizard.preview != null)) {
            passphrase.fill('\u0000')
            return
        }
        discardPreparedPreview()
        val version = previewVersion
        val passCopy = passphrase.copyOf()
        passphrase.fill('\u0000')
        updateWizard(RestoreWizardUiState(visible = true, running = true), SettingsUiMatrix.Loading)
        viewModelScope.launch {
            var candidate: RestorePreview? = null
            try {
                val wipeGeneration = currentWipeGeneration(service)
                val (label, preview) = withContext(restoreDispatcher) {
                    val name = displayName(source) ?: source.lastPathSegment
                    val inspected = appContext.contentResolver.openInputStream(source)?.use { input ->
                        service.inspect(input, passCopy).also { candidate = it }
                    } ?: throw IOException()
                    name to inspected
                }
                if (version != previewVersion) return@launch
                if (preview.scope != service.scope || currentWipeGeneration(service) != wipeGeneration) {
                    throw BackupIdentityMismatchException()
                }
                val summary = preview.toSummary(version)
                prepared = PreparedRestore(source, preview, version, wipeGeneration)
                candidate = null
                updateWizard(RestoreWizardUiState(visible = true, fileLabel = label, preview = summary))
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (version != previewVersion) return@launch
                updateWizard(
                    RestoreWizardUiState(visible = true, errorMessage = userSafeMessage(error, "检查备份失败")),
                    SettingsUiMatrix.error(retryable = true, message = "检查备份失败")
                )
            } finally {
                candidate?.discardSensitiveMaterial()
                passCopy.fill('\u0000')
            }
        }
    }

    override fun setRestoreMode(version: Long, mode: RestoreMode) {
        val wizard = uiState.value.restoreWizard
        if (wizard.running || wizard.preview?.version != version || wizard.mode == mode) return
        updateWizard(wizard.copy(mode = mode, resolutions = emptyMap(), errorMessage = null))
    }

    override fun setConflictResolution(version: Long, key: BackupRowKey?, resolution: BackupConflictResolution) {
        val wizard = uiState.value.restoreWizard
        val preview = wizard.preview ?: return
        if (wizard.running || preview.version != version || wizard.mode != RestoreMode.MERGE) return
        val next = when {
            key == null -> preview.conflicts.associate { it.key to resolution }
            preview.conflicts.any { it.key == key } -> wizard.resolutions + (key to resolution)
            else -> return
        }
        updateWizard(wizard.copy(resolutions = next))
    }

    override fun restoreBackup(confirmed: RestoreWizardUiState) {
        val service = backupService ?: return
        val request = prepared ?: return
        val wizard = uiState.value.restoreWizard
        if (uiState.value.restoreRefresh.running || wizard !== confirmed || !wizard.canConfirm ||
            wizard.preview?.version != request.version
        ) return
        // 本次确认只消费一次。提交期间由协程独占明文，退出页面也不会中途清零正在写入的附件。
        prepared = null
        updateWizard(wizard.copy(running = true), SettingsUiMatrix.Loading)
        viewModelScope.launch {
            val bookingChanged = wizard.plan?.actions?.any { (key, action) ->
                key.table == "library_booking_plans" &&
                    (action == RestoreRowAction.INSERT || action == RestoreRowAction.UPDATE || action == RestoreRowAction.REMOVE)
            } == true
            val steps = buildSet {
                add(RestoreRefreshStep.SEARCH)
                add(RestoreRefreshStep.REMINDERS)
                if (bookingChanged) add(RestoreRefreshStep.BOOKING_REMINDERS)
                add(RestoreRefreshStep.WIDGETS)
            }
            var enteringTransaction = false
            var savingCheckpoint = false
            var checkpoint = BackupRefreshCheckpoint()
            val report = try {
                recovery.join()
                if (service.scope != request.preview.scope) throw BackupIdentityMismatchException()
                withContext(restoreDispatcher) {
                    val input = appContext.contentResolver.openInputStream(request.source) ?: throw IOException()
                    input.use { request.preview.verifySource(it) }
                    withRestoreAccess(service, request.wipeGeneration) {
                        val store = checkNotNull(refreshStore)
                        savingCheckpoint = true
                        val previous = store.read()
                        val inherited = previous.recoverablePending + uiState.value.restoreRefresh.pending
                        checkpoint = BackupRefreshCheckpoint(
                            pending = steps + inherited,
                            commitUncertain = true,
                            priorBookingPending = RestoreRefreshStep.BOOKING_REMINDERS in inherited
                        )
                        // 回读确认待办落盘后才允许进入事务，进程在任意一侧被终止都只需刷新本机现状。
                        store.save(checkpoint)
                        savingCheckpoint = false
                        enteringTransaction = true
                        val committed = try {
                            service.restore(request.preview, wizard.mode, wizard.resolutions)
                        } catch (rejected: BackupException) {
                            // 校验拒绝或明确回滚时仅撤回本次待办，保留此前未完成的刷新。
                            val saved = saveRefreshProgress(previous)
                            mutableUiState.update { it.copy(restoreRefresh = it.restoreRefresh.copy(saved = saved)) }
                            throw rejected
                        }
                        checkpoint = BackupRefreshCheckpoint(checkpoint.pending)
                        val saved = saveRefreshProgress(checkpoint)
                        mutableUiState.update { it.copy(restoreRefresh = it.restoreRefresh.copy(saved = saved)) }
                        committed
                    }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                updateWizard(
                    RestoreWizardUiState(
                        visible = true,
                        errorMessage = when {
                            error is BackupException -> error.message
                            savingCheckpoint -> "无法保存刷新待办，未开始写入，请检查存储空间后重试"
                            !enteringTransaction -> "提交前无法复核文件，请重新选择并检查备份"
                            else -> "无法确认恢复结果，请先核对本机数据并重新检查备份"
                        }
                    ),
                    SettingsUiMatrix.error(retryable = true, message = "请重新检查备份")
                )
                if (enteringTransaction && error !is BackupException) {
                    refreshGeneration = request.wipeGeneration
                    refreshPending(service, checkpoint)
                }
                return@launch
            } finally {
                request.preview.discardSensitiveMaterial()
            }
            val result = "数据已提交，新增 " + report.insertedRows + "，更新 " + report.updatedRows +
                "，仅重置本机字段 " + report.resetOnlyRows + "，未变化 " + report.unchangedRows +
                "，保留 " + report.keptExistingRows + "，移除 " + report.removedRows
            refreshGeneration = request.wipeGeneration
            mutableUiState.update {
                it.copy(
                    matrix = SettingsUiMatrix.Content,
                    restoreWizard = RestoreWizardUiState(visible = true, resultMessage = result),
                    restoreRefresh = RestoreRefreshUiState(checkpoint.pending, running = true, saved = it.restoreRefresh.saved)
                )
            }
            refreshPending(service, checkpoint)
        }
    }

    override fun retryRestoreRefresh() {
        val service = backupService ?: return
        val state = uiState.value
        if (state.restoreWizard.running || state.restoreRefresh.running || state.restoreRefresh.pending.isEmpty()) return
        mutableUiState.update { it.copy(restoreRefresh = state.restoreRefresh.copy(running = true)) }
        viewModelScope.launch { refreshPending(service, state.restoreRefresh.toCheckpoint(), manualRetry = true) }
    }

    // 界面只接收可重试的项目。结果未知时，列表中的预约提醒一定来自上一次已确认的恢复。
    private fun RestoreRefreshUiState.toCheckpoint() = BackupRefreshCheckpoint(
        pending = pending,
        commitUncertain = commitUncertain,
        priorBookingPending = commitUncertain && RestoreRefreshStep.BOOKING_REMINDERS in pending
    )

    private fun saveRefreshProgress(checkpoint: BackupRefreshCheckpoint): Boolean = try {
        checkNotNull(refreshStore).save(checkpoint)
        true
    } catch (_: Exception) {
        false
    }

    private suspend fun refreshPending(
        service: BackupService,
        checkpoint: BackupRefreshCheckpoint,
        manualRetry: Boolean = false
    ) {
        val steps = checkpoint.recoverablePending
        var progress = RestoreRefreshUiState(steps, running = true, saved = uiState.value.restoreRefresh.saved,
            commitUncertain = checkpoint.commitUncertain)
        mutableUiState.update { it.copy(restoreRefresh = progress) }
        for (step in steps) {
            // 缺回执时不自动补排预约。跳过执行但保留旧待办，其他项成功落盘时也不能将它删掉。
            if (checkpoint.commitUncertain && step == RestoreRefreshStep.BOOKING_REMINDERS && !manualRetry) continue
            try {
                val next = progress.copy(pending = progress.pending - step)
                val saved = withContext(restoreDispatcher) {
                    withRestoreAccess(service, refreshGeneration) {
                        if (step == RestoreRefreshStep.SEARCH) service.refreshSearchIndex() else postRestoreHooks(step)
                        saveRefreshProgress(next.toCheckpoint())
                    }
                }
                progress = next.copy(saved = saved)
                mutableUiState.update { it.copy(restoreRefresh = progress) }
            } catch (_: Exception) {
                // 单项超时或异常保留为待处理，其他项仍可继续。宿主取消时让下一次启动接管。
                currentCoroutineContext().ensureActive()
            }
        }
        mutableUiState.update { it.copy(restoreRefresh = progress.copy(running = false)) }
    }

    private fun updateWizard(wizard: RestoreWizardUiState, matrix: SettingsUiMatrix = SettingsUiMatrix.Content) {
        mutableUiState.update { it.copy(matrix = matrix, restoreWizard = wizard) }
    }

    private fun currentWipeGeneration(service: BackupService): Long {
        val profileId = syncWorkProfileId ?: return 0L
        val active = AccountSessionCoordinator.getInstance(appContext).currentSnapshot()
        if (active == null || active !== restoreSession || active.profileId != profileId ||
            active.generation != syncWorkGeneration || active.repository.currentAccountScope != service.scope
        ) throw BackupIdentityMismatchException()
        val wipe = active.repository.profileDataWiper.wipeState.value
        if (!wipe.allowsAccess) throw BackupIdentityMismatchException()
        return wipe.generation
    }

    /** 解密和文档读取在锁外。写入持有会话与擦除屏障，拒绝同一档案切走再返回的旧确认。 */
    private suspend fun <T : Any> withRestoreAccess(
        service: BackupService,
        wipeGeneration: Long,
        block: suspend () -> T
    ): T {
        val profileId = syncWorkProfileId ?: return block()
        return AccountSessionCoordinator.getInstance(appContext).withActiveSession(profileId, syncWorkGeneration) { active ->
            if (currentWipeGeneration(service) != wipeGeneration) throw BackupIdentityMismatchException()
            active.repository.profileDataWiper.withProfileDataAccess(wipeGeneration, requireConfiguration = false, block = block)
        } ?: throw BackupIdentityMismatchException()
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
            api?.errorCode == "SYNC_CONSENT_REQUIRED" -> "请重新阅读并确认端到端加密同步协议（E2EE_CLOUD_SYNC）。"
            api?.errorCode == "SYNC_DEVICE_REVOKED" -> "本机同步设备已被撤销，请检查设备列表"
            api != null -> "云端同步失败（" + api.errorCode + "）"
            error is IOException -> "暂时无法连接同步服务，请检查网络后重试。"
            else -> "同步失败，请重试"
        }
    }

    private fun discardPreparedPreview() {
        previewVersion++
        prepared?.preview?.discardSensitiveMaterial()
        prepared = null
    }

    override fun onCleared() {
        discardPreparedPreview()
        super.onCleared()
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

    private fun RestorePreview.toSummary(version: Long): RestorePreviewSummary = RestorePreviewSummary(
        version = version,
        rows = rows,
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
                    postRestoreHooks = { step ->
                        when (step) {
                            RestoreRefreshStep.SEARCH -> error("搜索回填应由备份服务执行")
                            RestoreRefreshStep.BOOKING_REMINDERS ->
                                repository.libraryBookingExecutionEngine.restoreBookingReminders()
                            RestoreRefreshStep.REMINDERS -> {
                                ReminderCoordinator.getInstance(context.applicationContext).reconcileNow(
                                    reason = "BACKUP_RESTORE",
                                    forceRescheduleAlarms = true
                                )
                                val tasks = repository.campusServicesRepository.reminderDao().getAllActiveTasksSnapshot()
                                check(tasks.none {
                                    it.schedulerState == ReminderSchedulerState.ERROR.name &&
                                        (it.status == ReminderTaskStatus.PENDING.name || it.status == ReminderTaskStatus.SNOOZED.name)
                                }) { "部分提醒仍未安排" }
                            }
                            RestoreRefreshStep.WIDGETS ->
                                WidgetRefreshCoordinator.requestImmediateRefreshAll(context.applicationContext)
                        }
                    }
                )
            }
        }
    }
}
