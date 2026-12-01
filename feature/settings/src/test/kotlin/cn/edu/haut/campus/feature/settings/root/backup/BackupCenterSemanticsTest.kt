package cn.edu.haut.campus.feature.settings.root.backup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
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
            "Loading 态必须走确定性进度避免 Robolectric looper 挂死",
            composeRule.onAllNodesWithTag("campus_state_loading_determinate").fetchSemanticsNodes().isNotEmpty(),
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
}
