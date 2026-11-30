package cn.edu.haut.campus.feature.selectionsandbox

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import cn.edu.haut.campus.feature.selectionsandbox.preview.CourseSandboxPreviewFixtures
import cn.edu.haut.campus.feature.selectionsandbox.preview.CourseSandboxPreviewHarness
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/** 以沙盘界面复用的合成夹具记录 11 态，快照在开发机录制。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class CourseSandboxScreenRoborazziTest {
    @Test
    fun loadingGolden() {
        val wasPaused = ShadowChoreographer.isPaused()
        val originalFrameDelay = ShadowChoreographer.getFrameDelay()
        try {
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            ShadowChoreographer.setPaused(false)
            captureRoboImage {
                CourseSandboxPreviewHarness(CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.LOADING))
                LaunchedEffect(Unit) {
                    repeat(10) { withFrameNanos { } }
                    ShadowChoreographer.setPaused(true)
                }
            }
        } finally {
            ShadowChoreographer.setFrameDelay(originalFrameDelay)
            ShadowChoreographer.setPaused(wasPaused)
        }
    }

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
            CourseSandboxPreviewHarness(CourseSandboxPreviewFixtures.stateFor(status))
        }
    }
}
