package cn.edu.haut.campus.feature.search

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.feature.search.preview.GlobalSearchPreviewFixtures
import cn.edu.haut.campus.feature.search.preview.GlobalSearchStageNPreviewHarness
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 开发机截图覆盖阶段 S/N 统一状态矩阵与三种资料定位情形（14 张基线）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class GlobalSearchScreenRoborazziTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun loadingGolden() = captureStatus(GlobalSearchStatus.LOADING)
    @Test fun emptyGolden() = captureStatus(GlobalSearchStatus.EMPTY)
    @Test fun contentGolden() = captureStatus(GlobalSearchStatus.CONTENT)
    @Test fun partialGolden() = captureStatus(GlobalSearchStatus.PARTIAL)
    @Test fun staleGolden() = captureStatus(GlobalSearchStatus.STALE)
    @Test fun errorRetryableGolden() = captureStatus(GlobalSearchStatus.ERROR_RETRYABLE)
    @Test fun errorTerminalGolden() = captureStatus(GlobalSearchStatus.ERROR_TERMINAL)
    @Test fun needsPermissionGolden() = captureStatus(GlobalSearchStatus.NEEDS_PERMISSION)
    @Test fun needsLoginGolden() = captureStatus(GlobalSearchStatus.NEEDS_LOGIN)
    @Test fun offlineGolden() = captureStatus(GlobalSearchStatus.OFFLINE)
    @Test fun unsupportedGolden() = captureStatus(GlobalSearchStatus.UNSUPPORTED)

    @Test
    fun materialMetadataGolden() = capture(GlobalSearchPreviewFixtures.materialMetadata)

    @Test
    fun materialPageGolden() = capture(GlobalSearchPreviewFixtures.materialPage)

    @Test
    fun materialWithoutPageGolden() = capture(GlobalSearchPreviewFixtures.materialWithoutPage)

    private fun captureStatus(status: GlobalSearchStatus) {
        capture(GlobalSearchPreviewFixtures.stateFor(status))
    }

    private fun capture(state: GlobalSearchUiState) {
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = state,
                darkTheme = false,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }
}
