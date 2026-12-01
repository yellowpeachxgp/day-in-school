package cn.edu.haut.campus.feature.settings.root.backup

import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 备份中心 Roborazzi 基线（3 张既有黄金图）；完整状态矩阵由 BackupCenterPreviewFixtures.matrixStates 固定。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class BackupCenterRoborazziTest {
    @Test
    fun backupCenterContent() {
        capture(BackupCenterPreviewFixtures.content)
    }

    @Test
    fun backupCenterUnsupported() {
        capture(BackupCenterPreviewFixtures.unsupported)
    }

    @Test
    fun backupRestorePreview() {
        capture(BackupCenterPreviewFixtures.restorePreview)
    }

    private fun capture(state: BackupCenterUiState) {
        captureRoboImage {
            BackupCenterStageNPreviewHarness(
                state = state,
                darkTheme = false,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
    }
}
