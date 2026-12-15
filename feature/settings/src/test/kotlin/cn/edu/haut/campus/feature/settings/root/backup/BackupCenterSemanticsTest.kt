package cn.edu.haut.campus.feature.settings.root.backup

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import cn.edu.haut.campus.core.vault.BackupCategory
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.RestoreMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 阶段 N 备份中心无障碍、步骤向导与 UCR-003 语义测试。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-xhdpi")
class BackupCenterSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mainCardShowsSecurityBoundaryAnd48dpButtonsAt200PercentScale() {
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = BackupCenterPreviewFixtures.content,
                fontScale = 2.0f,
                reduceMotion = true,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup-security-boundary").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("本地备份不含 AI Key 与敏感凭据，恢复前可预览摘要", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.onNodeWithTag("backup-open-export")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("backup-open-restore")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun exportWizardShowsStepsSecurityBoundaryAndFriendlyPassphraseErrors() {
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = BackupCenterPreviewFixtures.exportWizard,
                fontScale = 2.0f,
                reduceMotion = true,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("第 1 步，共 2 步：1. 设置口令").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("本地备份不含 AI Key 与敏感凭据，恢复前可预览摘要", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )

        composeRule.onNodeWithTag("backup-export-passphrase").performScrollTo().performTextInput("short")
        composeRule.onNodeWithTag("backup-export-confirm").performScrollTo().performTextInput("mismatch")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("两次输入不一致").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-export-choose-target")
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun exportPickerReceivesOnlySelectedCategoriesAndRejectsEmptySelection() {
        val targetUri = Uri.parse("content://preview/selected.disbackup")
        val pickerOwner = FakeDocumentPickerOwner { targetUri }
        val exports = mutableListOf<BackupSelection>()
        val actions = object : BackupCenterUiAction by PreviewNoopBackupActions {
            override fun exportBackup(target: Uri, passphrase: CharArray, selection: BackupSelection) {
                passphrase.fill('\u0000')
                assertEquals(targetUri, target)
                exports += selection
            }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickerOwner) {
                BackupCenterStageNPreviewHarness(state = BackupCenterPreviewFixtures.exportWizard, actions = actions)
            }
        }
        composeRule.onNodeWithTag("backup-export-passphrase").performScrollTo().performTextInput("test-document")
        composeRule.onNodeWithTag("backup-export-confirm").performScrollTo().performTextInput("test-document")
        composeRule.onNodeWithTag("backup-export-choose-target").assertIsEnabled()
        composeRule.onNodeWithTag("backup-export-categories").performScrollTo().performClick()
        BackupCategory.entries.forEach {
            composeRule.onNodeWithTag("backup-category-" + it.name).performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("backup-export-choose-target").assertIsNotEnabled()
        composeRule.onNodeWithTag("backup-category-PERSONAL_EVENTS").performScrollTo().performClick()
        composeRule.onNodeWithTag("backup-export-choose-target").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(BackupSelection(setOf(BackupCategory.PERSONAL_EVENTS))), exports)
    }

    @Test
    fun scopeDialogAndLastRestoreTableRemainReachable() {
        var state by mutableStateOf(BackupCenterPreviewFixtures.content.copy(identityLabel = "示例校 · 乙档案"))
        composeRule.setContent { BackupCenterStageNPreviewHarness(state = state) }
        composeRule.onNodeWithTag("backup-owner").assertTextEquals("当前档案 · 示例校 · 乙档案")
        composeRule.onNodeWithTag("backup-coverage").performScrollTo().performClick()
        composeRule.onNodeWithText("专注会话（含运行记录）").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("已安装资料包").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("关闭").performClick()
        val preview = BackupCenterPreviewFixtures.samplePreview.copy(
            tables = (backupScopeRows.take(6).map { it.table } + "library_booking_plans").map {
                BackupTableSummary(it, 1, 0, 1, 0, 2)
            }
        )
        composeRule.runOnUiThread {
            state = state.copy(restoreWizard = RestoreWizardUiState(visible = true, preview = preview))
        }
        composeRule.onNodeWithText("恢复目标 · 示例校 · 乙档案").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("备份含预约或专注运行记录", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-tables-next").performScrollTo().performClick()
        composeRule.onNodeWithText("预约计划（含执行记录） · 共 1 条，新增 1，不变 0，冲突 0，替换时移除 2")
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun restoreWizardShowsPreviewSummaryAnd48dpConflictControls() {
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = BackupCenterPreviewFixtures.restorePreview,
                fontScale = 2.0f,
                reduceMotion = true,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("第 2 步，共 3 步：2. 预览与冲突").assertIsDisplayed()
        composeRule.onNodeWithTag("backup-restore-preview-summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup-restore-mode-merge")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("backup-conflict-keep")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("backup-conflict-use")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("backup-restore-run")
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun ucr003CloudSyncUnsupportedRendersCampusStateViewAndKeepsLocalBackupEnabled() {
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = BackupCenterPreviewFixtures.syncCloudUnsupported,
                darkTheme = true,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup-open-export").assertIsEnabled()
        composeRule.onNodeWithTag("backup-open-restore").assertIsEnabled()
        composeRule.onNodeWithTag("sync-matrix-banner").performScrollTo().assertIsDisplayed()
        assertTrue(
            "UCR-003 不可用态必须使用 CampusStateView(Unsupported)",
            composeRule.onAllNodesWithTag("campus_state_unsupported").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "不可用态不应展示可点击的开启同步按钮",
            composeRule.onAllNodesWithTag("sync-open-consent").fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            "不可用态文案应使用诚实中文而非路由错误",
            composeRule.onAllNodesWithText("Route not found", substring = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun allElevenMatrixStatesRenderCleanlyWithDeterminateLoading() {
        var currentState by mutableStateOf(BackupCenterPreviewFixtures.loading)
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(state = currentState, reduceMotion = true)
        }
        composeRule.waitForIdle()

        assertTrue(
            "ReducedMotion 下的 Loading 态必须走静态进度避免 Robolectric looper 挂死",
            composeRule.onAllNodesWithTag("campus_state_loading_reduced_motion").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "ReducedMotion 下不应渲染无限旋转加载指示器",
            composeRule.onAllNodesWithTag("campus_state_loading_indeterminate").fetchSemanticsNodes().isEmpty(),
        )

        BackupCenterPreviewFixtures.matrixStates.forEach { (key, state) ->
            composeRule.runOnUiThread { currentState = state }
            composeRule.waitForIdle()
            assertTrue(
                "矩阵状态 $key 应展示安全边界说明",
                composeRule.onAllNodesWithTag("backup-security-boundary").fetchSemanticsNodes().isNotEmpty(),
            )
        }
    }

    @Test
    fun restoreWizardChangingFileKeepsPreviousPreviewLabelAndDisablesRestoreUntilReinspected() {
        val uriB = Uri.parse("content://preview/backup-b.disbackup")
        val previewB = BackupCenterPreviewFixtures.samplePreview.copy(
            entryCount = 66,
            conflicts = emptyList(),
        )
        var currentState by mutableStateOf(
            BackupCenterPreviewFixtures.restorePreview.copy(
                restoreWizard = BackupCenterPreviewFixtures.restorePreview.restoreWizard.copy(
                    fileLabel = "backup-a.disbackup",
                    mode = RestoreMode.REPLACE,
                ),
            ),
        )
        val inspectedUris = mutableListOf<Uri>()
        val actions = object : BackupCenterUiAction by PreviewNoopBackupActions {
            override fun inspectBackup(source: Uri, passphrase: CharArray) {
                passphrase.fill('\u0000')
                inspectedUris += source
                currentState = currentState.copy(
                    restoreWizard = currentState.restoreWizard.copy(
                        fileLabel = source.lastPathSegment,
                        preview = previewB,
                        running = false,
                        errorMessage = null,
                    ),
                )
            }
        }
        val pickerOwner = FakeDocumentPickerOwner { uriB }

        composeRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickerOwner) {
                BackupCenterStageNPreviewHarness(
                    state = currentState,
                    reduceMotion = true,
                    actions = actions,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup-restore-preview-file-label")
            .performScrollTo()
            .assertTextEquals("文件：backup-a.disbackup")
        assertTrue(composeRule.onAllNodesWithTag("backup-restore-recheck-banner").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("backup-restore-run").assertIsEnabled()

        // 改选文件 B 但尚未点击「检查备份」
        composeRule.onNodeWithTag("backup-restore-toggle-source").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("backup-restore-choose-file").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 预览区必须仍显示已校验的 A，禁止篡改为 B，且出现重检横幅并禁用「开始恢复」
        composeRule.onNodeWithTag("backup-restore-preview-file-label")
            .performScrollTo()
            .assertTextEquals("文件：backup-a.disbackup")
        composeRule.onNodeWithTag("backup-restore-recheck-banner")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("备份文件或口令已变更，请先重新检查备份再执行恢复")
                .fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.onNodeWithTag("backup-restore-run").assertIsNotEnabled()

        // 输入口令并重新点击「检查备份」，加载 B 预览后恢复按钮重新启用
        composeRule.onNodeWithTag("backup-restore-passphrase")
            .performScrollTo()
            .performTextInput("preview-input-b")
        composeRule.onNodeWithTag("backup-inspect").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(uriB), inspectedUris)
        composeRule.onNodeWithTag("backup-restore-preview-file-label")
            .performScrollTo()
            .assertTextEquals("文件：backup-b.disbackup")
        assertTrue(composeRule.onAllNodesWithTag("backup-restore-recheck-banner").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("backup-restore-run").assertIsEnabled()
    }

    @Test
    fun restoreWizardEditingPassphraseDisablesRestoreUntilReinspected() {
        val initialState = BackupCenterPreviewFixtures.restorePreview.copy(
            restoreWizard = BackupCenterPreviewFixtures.restorePreview.restoreWizard.copy(
                fileLabel = "backup-a.disbackup",
                mode = RestoreMode.REPLACE,
            ),
        )
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = initialState,
                reduceMotion = true,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup-restore-run").assertIsEnabled()
        composeRule.onNodeWithTag("backup-restore-toggle-source").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("backup-restore-passphrase")
            .performScrollTo()
            .performTextInput("changed-input-value")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup-restore-preview-file-label")
            .performScrollTo()
            .assertTextEquals("文件：backup-a.disbackup")
        composeRule.onNodeWithTag("backup-restore-recheck-banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("backup-restore-run").assertIsNotEnabled()
    }

    @Test
    fun syncUnsupportedKeepsGeneratedRecoveryKeyDialogVisible() {
        val stateWithKey = BackupCenterPreviewFixtures.syncCloudUnsupported.copy(
            sync = BackupCenterPreviewFixtures.syncCloudUnsupported.sync.copy(
                consentDialog = E2eeSyncConsentDialogUiState(
                    visible = true,
                    generatedRecoveryKey = "dssk1.preview-only-recovery-key",
                ),
            ),
        )
        composeRule.setContent {
            BackupCenterStageNPreviewHarness(
                state = stateWithKey,
                reduceMotion = true,
            )
        }
        composeRule.waitForIdle()

        assertTrue(
            "不支持态仍应保留一次性恢复密钥抄写弹窗",
            composeRule.onAllNodesWithTag("sync-generated-recovery-key").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private class FakeDocumentPickerOwner(
        private val nextUriProvider: () -> Uri?,
    ) : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, nextUriProvider() as O)
            }
        }
    }
}
