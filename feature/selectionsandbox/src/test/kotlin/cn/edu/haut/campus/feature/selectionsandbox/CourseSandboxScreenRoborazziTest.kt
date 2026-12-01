package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.selectionsandbox.preview.CourseSandboxPreviewFixtures
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.ui.CourseSandboxScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 以沙盘界面复用的合成夹具记录 11 态，快照在开发机录制。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class CourseSandboxScreenRoborazziTest {
    @Test fun loadingGolden() = captureState(CourseSandboxStatus.LOADING)

    @Test fun emptyGolden() = captureState(CourseSandboxStatus.EMPTY)

    @Test fun contentGolden() = captureState(CourseSandboxStatus.CONTENT)

    @Test fun partialGolden() = captureState(CourseSandboxStatus.PARTIAL)

    @Test fun staleGolden() = captureState(CourseSandboxStatus.STALE)

    @Test fun errorRetryableGolden() = captureState(CourseSandboxStatus.ERROR_RETRYABLE)

    @Test fun errorTerminalGolden() = captureState(CourseSandboxStatus.ERROR_TERMINAL)

    @Test fun needsPermissionGolden() = captureState(CourseSandboxStatus.NEEDS_PERMISSION)

    @Test fun needsLoginGolden() = captureState(CourseSandboxStatus.NEEDS_LOGIN)

    @Test fun offlineGolden() = captureState(CourseSandboxStatus.OFFLINE)

    @Test fun unsupportedGolden() = captureState(CourseSandboxStatus.UNSUPPORTED)

    private fun captureState(status: CourseSandboxStatus) {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                CourseSandboxScreen(
                    state = CourseSandboxPreviewFixtures.stateFor(status),
                    onAction = {}
                )
            }
        }
    }
}
