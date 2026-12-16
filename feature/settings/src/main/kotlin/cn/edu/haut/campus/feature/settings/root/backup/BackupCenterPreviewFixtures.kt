package cn.edu.haut.campus.feature.settings.root.backup

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupRowConflict
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.RestoreRefreshStep
import cn.edu.haut.campus.core.vault.RestoreRowDifference
import cn.edu.haut.campus.core.vault.RestoreRowPreview
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflictResolution
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** W1-04 备份中心完整状态矩阵 fixtures；截图与 UI wiring 共用。 */
object BackupCenterPreviewFixtures {
    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)

    val samplePreview = RestorePreviewSummary(
        version = 1L,
        rows = buildList {
            add(RestoreRowPreview(BackupRowKey("courses", "t:8:course-1"), RestoreRowDifference.CONFLICT))
            add(RestoreRowPreview(BackupRowKey("personal_events", "本机日程"), RestoreRowDifference.LOCAL_ONLY))
            add(RestoreRowPreview(BackupRowKey("blob_store", "本机附件"), RestoreRowDifference.LOCAL_ONLY, 128L))
            repeat(2) {
                add(RestoreRowPreview(BackupRowKey("blob_store", "附件-$it"), RestoreRowDifference.NEW, null, 256L))
            }
            add(RestoreRowPreview(BackupRowKey("courses", "新课程"), RestoreRowDifference.NEW))
            repeat(36) {
                add(RestoreRowPreview(
                    BackupRowKey("personal_events", "日程-$it"), RestoreRowDifference.SAME,
                    generatedColumns = setOf("provenanceJson")
                ))
            }
        },
        formatVersion = 1,
        schemaVersion = 12,
        entryCount = 42,
        insertCount = 3,
        unchangedCount = 36,
        removableCount = 2,
        conflicts = listOf(
            BackupRowConflict(
                key = BackupRowKey("courses", "t:8:course-1"),
                existingSha256 = shaA,
                incomingSha256 = shaB
            )
        ),
        tables = listOf(
            BackupTableSummary("courses", 2, 0, 1, 1, 0),
            BackupTableSummary("personal_events", 36, 36, 0, 0, 1),
            BackupTableSummary("blob_store", 2, 0, 2, 0, 1)
        )
    )

    private val sampleSyncConflict = E2eeSyncConflictSummary(
        id = "sc-preview",
        table = "courses",
        rowKey = "t:8:course-1",
        kind = "CONCURRENT_UPDATE",
        reason = "本机与远端同时修改同一逻辑行，未静默覆盖",
        localExcerpt = "{\"row\":{\"name\":{\"type\":\"text\",\"value\":\"本机课程名\"}}}",
        remoteExcerpt = "{\"row\":{\"name\":{\"type\":\"text\",\"value\":\"远端课程名\"}}}",
        remoteDeletion = false,
        localDeletion = false
    )

    private val sampleDevices = listOf(
        E2eeSyncDeviceSummary(
            deviceId = "a1b2c3d4-0000-4000-8000-000000000001",
            deviceIdShort = "a1b2c3d4",
            label = "本机 Android",
            status = "ACTIVE",
            currentDevice = true,
            lastSeenAt = "2026-11-28T08:00:00Z"
        ),
        E2eeSyncDeviceSummary(
            deviceId = "e5f60708-0000-4000-8000-000000000002",
            deviceIdShort = "e5f60708",
            label = "旧平板",
            status = "ACTIVE",
            currentDevice = false,
            lastSeenAt = "2026-11-27T08:00:00Z"
        )
    )

    private fun syncPanel(matrix: SettingsUiMatrix, conflicts: List<E2eeSyncConflictSummary> = emptyList()) = E2eeSyncPanelUiState(
        matrix = matrix,
        enabled = matrix.status != SettingsUiMatrix.Status.EMPTY,
        deviceIdShort = "a1b2c3d4",
        syncSpaceIdShort = "space01",
        lastRunSummary = "拉取 1，应用 1，上传 1，删除 0，冲突 " + conflicts.size + "，超限 0",
        conflicts = conflicts,
        devices = if (matrix.status == SettingsUiMatrix.Status.EMPTY) emptyList() else sampleDevices
    )

    val loading = BackupCenterUiState(matrix = SettingsUiMatrix.Loading, sync = syncPanel(SettingsUiMatrix.Loading))
    val empty = BackupCenterUiState(matrix = SettingsUiMatrix.Empty, sync = syncPanel(SettingsUiMatrix.Empty))
    val content = BackupCenterUiState(matrix = SettingsUiMatrix.Content, sync = syncPanel(SettingsUiMatrix.Content))
    val partial = BackupCenterUiState(matrix = SettingsUiMatrix.Partial, sync = syncPanel(SettingsUiMatrix.Partial, listOf(sampleSyncConflict)))
    val stale = BackupCenterUiState(matrix = SettingsUiMatrix.Stale, sync = syncPanel(SettingsUiMatrix.Stale))
    val errorRetryable = BackupCenterUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "备份错误（可重试）"), sync = syncPanel(SettingsUiMatrix.error(retryable = true, message = "同步错误（可重试）")))
    val errorTerminal = BackupCenterUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "备份错误（不可重试）"), sync = syncPanel(SettingsUiMatrix.error(retryable = false, message = "同步错误（不可重试）")))
    val needsPermission = BackupCenterUiState(matrix = SettingsUiMatrix.NeedsPermission, sync = syncPanel(SettingsUiMatrix.NeedsPermission))
    val needsLogin = BackupCenterUiState(matrix = SettingsUiMatrix.NeedsLogin, sync = syncPanel(SettingsUiMatrix.NeedsLogin))
    val offline = BackupCenterUiState(matrix = SettingsUiMatrix.Offline, sync = syncPanel(SettingsUiMatrix.Offline))
    val unsupported = BackupCenterUiState(matrix = SettingsUiMatrix.Unsupported, serviceAvailable = false, sync = E2eeSyncPanelUiState(matrix = SettingsUiMatrix.Unsupported, serviceAvailable = false))

    val exportWizard = content.copy(
        exportWizard = ExportWizardUiState(visible = true)
    )

    val syncConsent = content.copy(
        sync = content.sync.copy(consentDialog = E2eeSyncConsentDialogUiState(visible = true))
    )

    val syncRecoveryKey = content.copy(
        sync = content.sync.copy(
            consentDialog = E2eeSyncConsentDialogUiState(
                visible = true,
                generatedRecoveryKey = "dssk1.preview-preview-preview-preview"
            )
        )
    )

    val syncConflict = partial
    val restorePreview = content.copy(
        restoreWizard = RestoreWizardUiState(
            visible = true,
            fileLabel = "fixture-backup.disbackup",
            preview = samplePreview
        )
    )

    val restoreReplace = restorePreview.copy(
        restoreWizard = restorePreview.restoreWizard.copy(mode = RestoreMode.REPLACE)
    )

    val matrixStates: Map<String, BackupCenterUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    // --- 阶段 N 增量夹具（只增不删，全部为合成数据，不含任何真实邮箱/学号/口令） ---

    /** UCR-003 云端暂未启用端到端同步时的独立降级态：本地加密备份依然完整可用。 */
    val syncCloudUnsupported: BackupCenterUiState = content.copy(
        sync = E2eeSyncPanelUiState(
            matrix = SettingsUiMatrix.Unsupported,
            serviceAvailable = false,
            enabled = false,
            lastErrorMessage = "当前云端暂未启用端到端同步",
        ),
    )

    val unavailableWhileEnabled = syncCloudUnsupported.copy(
        sync = syncCloudUnsupported.sync.copy(enabled = true, running = true)
    )
    val localStopPendingCloud = syncCloudUnsupported.copy(
        sync = syncCloudUnsupported.sync.copy(stopReceipt = SyncStopReceipt(true, false, false))
    )

    /** 导出向导口令/写盘失败示例（中文安全提示，不暴露异常堆栈）。 */
    val exportWizardError: BackupCenterUiState = content.copy(
        exportWizard = ExportWizardUiState(
            visible = true,
            errorMessage = "导出备份失败，请确认存储空间与口令后重试",
        ),
    )

    /** 恢复向导第一步（选择文件与口令）。 */
    val restoreWizardStepOne: BackupCenterUiState = content.copy(
        restoreWizard = RestoreWizardUiState(visible = true),
    )

    /** 恢复向导完成态（单事务提交摘要）。 */
    val restoreWizardCompleted: BackupCenterUiState = content.copy(
        restoreWizard = RestoreWizardUiState(
            visible = true,
            fileLabel = "fixture-backup.disbackup",
            resultMessage = "数据已提交，新增 3，更新 1，未变化 36，保留 2，移除 0",
        ),
    )
    val restoreRefreshFailed = restoreWizardCompleted.copy(
        restoreRefresh = RestoreRefreshUiState(setOf(RestoreRefreshStep.SEARCH, RestoreRefreshStep.REMINDERS))
    )
    val restoreCommitUncertain = content.copy(
        restoreRefresh = RestoreRefreshUiState(setOf(RestoreRefreshStep.SEARCH), commitUncertain = true)
    )
    val restoreRefreshing = restoreRefreshFailed.copy(
        restoreRefresh = restoreRefreshFailed.restoreRefresh.copy(running = true)
    )
}

internal object PreviewNoopBackupActions : BackupCenterUiAction {
    override fun openExportWizard() = Unit
    override fun closeExportWizard() = Unit
    override fun exportBackup(target: Uri, passphrase: CharArray, selection: BackupSelection) = passphrase.fill('\u0000')
    override fun openRestoreWizard() = Unit
    override fun closeRestoreWizard() = Unit
    override fun inspectBackup(source: Uri, passphrase: CharArray) = Unit
    override fun invalidateRestoreSource() = Unit
    override fun setRestoreMode(version: Long, mode: RestoreMode) = Unit
    override fun setConflictResolution(version: Long, key: BackupRowKey?, resolution: BackupConflictResolution) = Unit
    override fun restoreBackup(confirmed: RestoreWizardUiState) = Unit
    override fun retryRestoreRefresh() = Unit
    override fun openSyncConsent() = Unit
    override fun closeSyncConsent() = Unit
    override fun enableSyncWithNewKey(deviceLabel: String) = Unit
    override fun enableSyncWithRecoveryKey(deviceLabel: String, recoveryKey: String) = Unit
    override fun runSyncNow() = Unit
    override fun disableSync() = Unit
    override fun resetSyncStateForRekey() = Unit
    override fun revokeSyncDevice(deviceId: String) = Unit
    override fun resolveSyncConflict(conflictId: String, resolution: E2eeSyncConflictResolution) = Unit
}

@Composable
internal fun BackupCenterStageNPreviewHarness(
    state: BackupCenterUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    actions: BackupCenterUiAction = PreviewNoopBackupActions,
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
        uiDesignStyleKey = uiDesignStyleKey,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
        ) {
            BackupCenterSection(state = state, actions = actions)
        }
    }
}

@Preview(name = "备份中心 Content 浅色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun BackupCenterContentLightPreview() {
    BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.content)
}

@Preview(name = "备份中心 Content 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun BackupCenterContentDarkPreview() {
    BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.content, darkTheme = true)
}

@Preview(name = "备份中心 Content 200% 字号", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun BackupCenterContentFont200Preview() {
    BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.content, fontScale = 2.0f)
}

@Preview(name = "备份中心 导出向导", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun BackupCenterExportWizardPreview() {
    BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.exportWizard)
}

@Preview(name = "备份中心 恢复预览 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun BackupCenterRestorePreviewDarkPreview() {
    BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.restorePreview, darkTheme = true)
}

@Preview(name = "备份中心 UCR-003 云同步不可用", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun BackupCenterSyncUnsupportedPreview() {
    BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.syncCloudUnsupported)
}
