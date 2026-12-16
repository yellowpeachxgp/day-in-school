package cn.edu.haut.campus.feature.settings.root.backup

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflictResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupCenterSectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun entryButtonsInvokeWizardActions() {
        val actions = RecordingActions()
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.content, actions = actions)
        }

        composeRule.onNodeWithTag("backup-open-export").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("backup-open-restore").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(listOf("open-export", "open-restore"), actions.events)
    }

    @Test
    fun exportWizardValidatesPassphraseBeforeChoosingTarget() {
        composeRule.setContent {
            BackupCenterSection(state = BackupCenterPreviewFixtures.exportWizard, actions = RecordingActions())
        }

        composeRule.onNodeWithText("导出加密备份").assertIsDisplayed()
        composeRule.onNodeWithTag("backup-export-choose-target").assertIsNotEnabled()
        composeRule.onNodeWithTag("backup-export-passphrase").performScrollTo().assertIsDisplayed().performTextInput("correct horse")
        composeRule.onNodeWithTag("backup-export-confirm").performScrollTo().assertIsDisplayed().performTextInput("correct horse")
        composeRule.onNodeWithTag("backup-export-choose-target").assertIsEnabled()
    }

    @Test
    fun restorePreviewShowsCountsConflictAndRunsRestore() {
        val actions = RecordingActions()
        val conflictKey = BackupCenterPreviewFixtures.samplePreview.conflicts.single().key
        val resolvedState = BackupCenterPreviewFixtures.restorePreview.copy(
            restoreWizard = BackupCenterPreviewFixtures.restorePreview.restoreWizard.copy(
                resolutions = mapOf(conflictKey to BackupConflictResolution.USE_BACKUP)
            )
        )
        composeRule.setContent {
            BackupCenterSection(state = resolvedState, actions = actions)
        }

        composeRule.onNodeWithText("文件格式 v1 · 数据结构 v12 · 共 42 项").assertIsDisplayed()
        composeRule.onNodeWithText("冲突行（逐条选择）").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-conflict-use").performScrollTo().performClick()
        composeRule.onNodeWithTag("backup-restore-run").assertIsEnabled().performClick()

        assertTrue(actions.events.contains("resolve:courses:USE_BACKUP"))
        assertFalse(actions.events.contains("restore"))
        composeRule.onNodeWithTag("backup-restore-confirm").performClick()
        assertEquals(1, actions.events.count { it == "restore" })
    }

    @Test
    fun replaceExplainsLocalOnlyRowsHidesChoicesAndAllowsCancellation() {
        val actions = RecordingActions()
        composeRule.setContent {
            BackupCenterSection(state = BackupCenterPreviewFixtures.restoreReplace, actions = actions)
        }
        composeRule.onNodeWithTag("backup-restore-removals").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-restore-resets").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("仅重置本机字段 · personal_events · 日程-0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("移除 · personal_events · 本机日程").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("本机附件 128 字节").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("全部保留本机").assertDoesNotExist()
        composeRule.onNodeWithTag("backup-conflict-keep").assertDoesNotExist()
        composeRule.onNodeWithTag("backup-conflict-use").assertDoesNotExist()
        composeRule.onNodeWithTag("backup-restore-run").performClick()
        composeRule.onNodeWithTag("backup-restore-resets").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-restore-cancel").performClick()
        composeRule.onNodeWithTag("backup-restore-run").assertIsEnabled()
        assertTrue(actions.events.isEmpty())
    }

    @Test
    fun moreThanTwentyConflictsCanBeResolvedIndividually() {
        val actions = RecordingActions()
        val sample = BackupCenterPreviewFixtures.samplePreview
        val conflicts = List(21) { index ->
            sample.conflicts.single().copy(key = BackupRowKey("courses", "course-$index"))
        }
        val preview = sample.copy(
            conflicts = conflicts,
            rows = conflicts.map { sample.rows.first().copy(key = it.key) }
        )
        val fixture = BackupCenterPreviewFixtures.restorePreview
        composeRule.setContent {
            BackupCenterSection(state = fixture.copy(restoreWizard = fixture.restoreWizard.copy(preview = preview)), actions = actions)
        }
        repeat(2) { composeRule.onNodeWithTag("backup-restore-next").performScrollTo().performClick() }
        composeRule.onNodeWithText("待选择 · courses · course-20").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-conflict-keep").performScrollTo().performClick()
        assertTrue(actions.events.contains("resolve:courses:KEEP_EXISTING"))
    }

    @Test
    fun interruptedCommitShowsUncertaintyWithoutSuccessMessage() {
        composeRule.setContent {
            BackupCenterSection(state = BackupCenterPreviewFixtures.restoreCommitUncertain, actions = RecordingActions())
        }
        composeRule.onNodeWithTag("backup-refresh-uncertain").assertExists()
        composeRule.onNodeWithText("数据已提交", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("backup-refresh-retry").assertIsEnabled()
    }

    @Test
    fun committedWithPendingRefreshOnlyOffersRefreshAndClose() {
        val actions = RecordingActions()
        composeRule.setContent {
            BackupCenterSection(state = BackupCenterPreviewFixtures.restoreRefreshFailed, actions = actions)
        }
        composeRule.onNodeWithTag("backup-inspect").assertDoesNotExist()
        composeRule.onNodeWithTag("backup-restore-run").assertDoesNotExist()
        composeRule.onNodeWithTag("backup-refresh-retry").performScrollTo().performClick()
        assertEquals(listOf("refresh"), actions.events)
    }

    @Test
    fun syncPanelOpenConsentInvokesAction() {
        val actions = RecordingActions()
        val disabledSyncState = BackupCenterPreviewFixtures.content.copy(
            sync = BackupCenterPreviewFixtures.content.sync.copy(enabled = false, matrix = cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix.Empty)
        )
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(state = disabledSyncState, actions = actions)
        }

        composeRule.onNodeWithTag("sync-open-consent").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(actions.events.contains("sync-open-consent"))
    }

    @Test
    fun unsupportedCloudStillLetsRunningDeviceStopWithoutShowingEnableOrRun() {
        val actions = RecordingActions()
        composeRule.setContent {
            // 正式设置页由外层滚动容器承载整张卡片，使用相同的测量约束和真实指针点击。
            BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.unavailableWhileEnabled, actions = actions)
        }
        composeRule.onNodeWithTag("sync-open-consent").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-run-now").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-disable")
            .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(listOf("sync-disable"), actions.events) }
    }

    @Test
    fun localStopIsSingleFlightAndUnconfirmedResultCanBeRetriedAtLargeFont() {
        val actions = RecordingActions()
        val state = mutableStateOf(BackupCenterPreviewFixtures.unavailableWhileEnabled)
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(state = state.value, actions = actions, fontScale = 2f)
        }
        composeRule.onNodeWithTag("sync-disable").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("sync-disable"), actions.events)
            state.value = state.value.copy(sync = state.value.sync.copy(stopping = true))
        }
        composeRule.onNodeWithTag("sync-stop-progress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync-disable").performScrollTo().assertIsNotEnabled()
        composeRule.runOnIdle {
            state.value = state.value.copy(sync = state.value.sync.copy(
                enabled = false, running = false, stopping = false, localStateUnknown = true,
                stopReceipt = SyncStopReceipt(false, false, false)
            ))
        }
        composeRule.onNodeWithTag("sync-disable").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("sync-disable", "sync-disable"), actions.events)
            state.value = BackupCenterPreviewFixtures.localStopPendingCloud
        }
        composeRule.onNodeWithTag("sync-stop-receipt").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync-disable").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-open-consent").assertDoesNotExist()
        composeRule.onNodeWithTag("sync-run-now").assertDoesNotExist()
    }

    @Test
    fun localReceiptDoesNotImplyRemoteSuccess() {
        composeRule.setContent {
            BackupCenterSection(state = BackupCenterPreviewFixtures.localStopPendingCloud, actions = RecordingActions())
        }
        composeRule.onNodeWithText("本机已停止同步", substring = true).assertExists()
        composeRule.onNodeWithText("云端授权撤回待确认", substring = true).assertExists()
        composeRule.onNodeWithText("云端设备撤销待确认", substring = true).assertExists()
    }

    @Test
    fun syncConsentShowsOneTimeRecoveryKeyState() {
        composeRule.setContent {
            BackupCenterSection(state = BackupCenterPreviewFixtures.syncRecoveryKey, actions = RecordingActions())
        }
        composeRule.onNodeWithText("开启端到端跨设备同步").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("sync-generated-recovery-key").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun syncConflictShowsTwoVersionsAndResolutionActions() {
        val actions = RecordingActions()
        val conflict = E2eeSyncConflictSummary(
            id = "sc-preview",
            table = "courses",
            rowKey = "t:8:course-1",
            kind = "CONCURRENT_UPDATE",
            reason = "本机与远端同时修改同一逻辑行，未静默覆盖",
            localExcerpt = "local-version",
            remoteExcerpt = "remote-version",
            remoteDeletion = false,
            localDeletion = false
        )
        composeRule.setContent {
            SyncConflictRow(conflict, actions, enabled = true)
        }

        assertTrue(composeRule.onAllNodesWithTag("sync-conflict-local").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithTag("sync-conflict-remote").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("sync-conflict-keep-local").performClick()
        composeRule.onNodeWithTag("sync-conflict-use-remote").performClick()

        assertTrue(actions.events.contains("sync-resolve:sc-preview:KEEP_LOCAL"))
        assertTrue(actions.events.contains("sync-resolve:sc-preview:USE_REMOTE"))
    }

    @Test
    fun fourthRemoteDeletionCanBeReviewedBeforeChoosingIt() {
        val actions = RecordingActions()
        val template = BackupCenterPreviewFixtures.syncConflict
        val sample = template.sync.conflicts.single()
        val conflicts = (1..4).map { number ->
            sample.copy(id = "choice-$number", rowKey = "row-$number", remoteDeletion = number == 4)
        }
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = template.copy(sync = template.sync.copy(conflicts = conflicts)), actions = actions
            )
        }
        composeRule.onNodeWithTag("sync-conflicts-next").performScrollTo().performClick()
        composeRule.onNodeWithTag("sync-conflicts-next").assertIsNotEnabled()
        composeRule.onNodeWithTag("sync-conflict-use-remote").performScrollTo().performClick()
        assertEquals(listOf("sync-resolve:choice-4:USE_REMOTE"), actions.events)
        composeRule.onNodeWithTag("sync-conflicts-previous").performScrollTo().performClick()
        assertEquals(3, composeRule.onAllNodesWithTag("sync-conflict-use-remote").fetchSemanticsNodes().size)
    }

    @Test
    fun previewFixturesCoverElevenRequiredStates() {
        assertEquals(
            setOf(
                "loading", "empty", "content", "partial", "stale", "error_retryable", "error_terminal",
                "needs_permission", "needs_login", "offline", "unsupported"
            ),
            BackupCenterPreviewFixtures.matrixStates.keys
        )
    }

    private class RecordingActions : BackupCenterUiAction {
        val events = mutableListOf<String>()
        override fun openExportWizard() { events += "open-export" }
        override fun closeExportWizard() { events += "close-export" }
        override fun exportBackup(target: Uri, passphrase: CharArray, selection: BackupSelection) { events += "export" }
        override fun openRestoreWizard() { events += "open-restore" }
        override fun closeRestoreWizard() { events += "close-restore" }
        override fun inspectBackup(source: Uri, passphrase: CharArray) { events += "inspect" }
        override fun invalidateRestoreSource() { events += "invalidate" }
        override fun setRestoreMode(version: Long, mode: RestoreMode) { events += "mode:" + mode.name }
        override fun setConflictResolution(version: Long, key: BackupRowKey?, resolution: BackupConflictResolution) {
            events += "resolve:" + key?.table + ":" + resolution.name
        }
        override fun restoreBackup(confirmed: RestoreWizardUiState) { events += "restore" }
        override fun retryRestoreRefresh() { events += "refresh" }
        override fun openSyncConsent() { events += "sync-open-consent" }
        override fun closeSyncConsent() { events += "sync-close-consent" }
        override fun enableSyncWithNewKey(deviceLabel: String) { events += "sync-enable-new" }
        override fun enableSyncWithRecoveryKey(deviceLabel: String, recoveryKey: String) { events += "sync-enable-existing" }
        override fun runSyncNow() { events += "sync-run" }
        override fun disableSync() { events += "sync-disable" }
        override fun resetSyncStateForRekey() { events += "sync-reset-rekey" }
        override fun revokeSyncDevice(deviceId: String) { events += "sync-revoke:" + deviceId.take(8) }
        override fun resolveSyncConflict(conflictId: String, resolution: E2eeSyncConflictResolution) {
            events += "sync-resolve:" + conflictId + ":" + resolution.name
        }
    }
}
