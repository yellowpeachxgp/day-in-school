package cn.edu.haut.campus.feature.settings.root.backup

import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 阶段 N 备份中心与 UCR-003 增量 Roborazzi 基线：覆盖浅/深/200% + 导出向导 + 恢复预览 + 云同步不可用态。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class BackupCenterThemeScaleRoborazziTest {

    @Test
    fun backupCenterContentDark() {
        capture(BackupCenterPreviewFixtures.content, darkTheme = true, fontScale = 1f)
    }

    @Test
    fun backupCenterContentFont200() {
        capture(BackupCenterPreviewFixtures.content, darkTheme = false, fontScale = 2.0f)
    }

    @Test
    fun backupExportWizardLight() {
        capture(BackupCenterPreviewFixtures.exportWizard, darkTheme = false, fontScale = 1f)
    }

    @Test
    fun backupExportWizardDark() {
        capture(BackupCenterPreviewFixtures.exportWizard, darkTheme = true, fontScale = 1f)
    }

    @Test
    fun backupRestorePreviewDark() {
        capture(BackupCenterPreviewFixtures.restorePreview, darkTheme = true, fontScale = 1f)
    }

    @Test
    fun backupRestorePreviewFont200() {
        capture(BackupCenterPreviewFixtures.restorePreview, darkTheme = false, fontScale = 2.0f)
    }

    @Test
    fun backupSyncCloudUnsupportedLight() {
        capture(BackupCenterPreviewFixtures.syncCloudUnsupported, darkTheme = false, fontScale = 1f)
    }

    @Test
    fun backupSyncCloudUnsupportedDark() {
        capture(BackupCenterPreviewFixtures.syncCloudUnsupported, darkTheme = true, fontScale = 1f)
    }

    @Test
    fun backupSyncCloudUnsupportedFont200() {
        capture(BackupCenterPreviewFixtures.syncCloudUnsupported, darkTheme = false, fontScale = 2.0f)
    }

    private fun capture(
        state: BackupCenterUiState,
        darkTheme: Boolean,
        fontScale: Float,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            captureRoboImage {
                BackupCenterStageNPreviewHarness(
                    state = state,
                    darkTheme = darkTheme,
                    fontScale = fontScale,
                    reduceMotion = true,
                )
            }
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }
}
