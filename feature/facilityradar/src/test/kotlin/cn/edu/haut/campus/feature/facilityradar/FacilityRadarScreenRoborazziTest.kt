package cn.edu.haut.campus.feature.facilityradar

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarPreviewFixtures
import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarPreviewHarness
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/** 设施雷达 11 态矩阵截图；golden 只允许在 devbox Linux 录制。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class FacilityRadarScreenRoborazziTest {
    @Test
    fun loadingGolden() {
        val wasPaused = ShadowChoreographer.isPaused()
        val originalFrameDelay = ShadowChoreographer.getFrameDelay()
        try {
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            ShadowChoreographer.setPaused(false)
            captureRoboImage {
                FacilityRadarPreviewHarness(FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.LOADING))
                LaunchedEffect(Unit) {
                    // 推进到加载进度弧可见的帧，再暂停后续帧以完成比对。
                    withFrameNanos { }
                    repeat(10) { withFrameNanos { } }
                    ShadowChoreographer.setPaused(true)
                }
            }
        } finally {
            ShadowChoreographer.setFrameDelay(originalFrameDelay)
            ShadowChoreographer.setPaused(wasPaused)
        }
    }

    @Test
    fun emptyGolden() = capture(FacilityRadarStatus.EMPTY)

    @Test
    fun contentGolden() = capture(FacilityRadarStatus.CONTENT)

    @Test
    fun partialGolden() = capture(FacilityRadarStatus.PARTIAL)

    @Test
    fun staleGolden() = capture(FacilityRadarStatus.STALE)

    @Test
    fun errorRetryableGolden() = capture(FacilityRadarStatus.ERROR_RETRYABLE)

    @Test
    fun errorTerminalGolden() = capture(FacilityRadarStatus.ERROR_TERMINAL)

    @Test
    fun needsPermissionGolden() = capture(FacilityRadarStatus.NEEDS_PERMISSION)

    @Test
    fun needsLoginGolden() = capture(FacilityRadarStatus.NEEDS_LOGIN)

    @Test
    fun offlineGolden() = capture(FacilityRadarStatus.OFFLINE)

    @Test
    fun unsupportedGolden() = capture(FacilityRadarStatus.UNSUPPORTED)

    private fun capture(status: FacilityRadarStatus) {
        captureRoboImage {
            FacilityRadarPreviewHarness(FacilityRadarPreviewFixtures.stateFor(status))
        }
    }
}
