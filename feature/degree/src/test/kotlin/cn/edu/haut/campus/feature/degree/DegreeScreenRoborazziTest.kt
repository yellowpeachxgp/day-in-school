package cn.edu.haut.campus.feature.degree

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import cn.edu.haut.campus.feature.degree.preview.DegreePreviewFixtures
import cn.edu.haut.campus.feature.degree.state.DegreeUiState
import cn.edu.haut.campus.feature.degree.ui.DegreeScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DegreeScreenRoborazziTest {
    @Test
    fun loadingGolden() {
        val wasPaused = ShadowChoreographer.isPaused()
        val frameDelay = ShadowChoreographer.getFrameDelay()
        try {
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            ShadowChoreographer.setPaused(false)
            captureRoboImage {
                DegreeFixture(DegreePreviewFixtures.loading())
                LaunchedEffect(Unit) {
                    // 与成绩页基线一致，定在进度指示器可见的帧。
                    withFrameNanos { }
                    repeat(10) { withFrameNanos { } }
                    ShadowChoreographer.setPaused(true)
                }
            }
        } finally {
            ShadowChoreographer.setFrameDelay(frameDelay)
            ShadowChoreographer.setPaused(wasPaused)
        }
    }

    @Test fun emptyGolden() = capture(DegreePreviewFixtures.empty())
    @Test fun readyDerivedGolden() = capture(DegreePreviewFixtures.readyDerived())
    @Test fun readyEstimatedGolden() = capture(DegreePreviewFixtures.readyEstimatedUnconfirmed())
    @Test fun readyUnclassifiedGolden() = capture(DegreePreviewFixtures.readyWithUnclassified())
    @Test fun importDialogGolden() = capture(DegreePreviewFixtures.importDialogOpen())
    @Test fun overrideDialogGolden() = capture(DegreePreviewFixtures.overrideDialogOpen())
    @Test fun errorGolden() = capture(DegreePreviewFixtures.error())

    private fun capture(state: DegreeUiState) = captureRoboImage { DegreeFixture(state) }
}

@androidx.compose.runtime.Composable
private fun DegreeFixture(state: DegreeUiState) {
    MaterialTheme { DegreeScreen(state = state, onAction = {}, onBack = {}) }
}
