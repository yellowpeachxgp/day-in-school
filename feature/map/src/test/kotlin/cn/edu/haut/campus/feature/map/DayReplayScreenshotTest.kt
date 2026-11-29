package cn.edu.haut.campus.feature.map

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewScenario
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Duration
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/** 一日回放状态矩阵 Roborazzi 基线；夹具不访问网络、定位或 Repository。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DayReplayScreenshotTest {
    companion object {
        @BeforeClass
        @JvmStatic
        fun disableNondeterministicTileLoading() {
            CampusTileCache.tileLoadingEnabled = false
            CampusTileCache.clearAllForPreview()
        }

        @AfterClass
        @JvmStatic
        fun restoreTileLoading() {
            CampusTileCache.tileLoadingEnabled = true
        }
    }

    @Test fun content() = capture(DayReplayPreviewFixtures.content)
    @Test fun walking() = capture(DayReplayPreviewFixtures.walking)
    @Test fun comparison() = capture(DayReplayPreviewFixtures.comparison)
    @Test fun emptyDay() = capture(DayReplayPreviewFixtures.emptyDay)
    @Test fun unresolved() = capture(DayReplayPreviewFixtures.unresolved)
    @Test
    fun loading() {
        val wasPaused = ShadowChoreographer.isPaused()
        val originalFrameDelay = ShadowChoreographer.getFrameDelay()
        try {
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            ShadowChoreographer.setPaused(false)
            captureRoboImage {
                DayReplayPreviewScenario(DayReplayPreviewFixtures.loading)
                LaunchedEffect(Unit) {
                    // 从动画首帧推进 160 毫秒，捕获清楚可见的加载进度弧。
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

    private fun capture(state: DayReplayUiState) {
        captureRoboImage {
            DayReplayPreviewScenario(state)
        }
    }
}
