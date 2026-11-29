package cn.edu.haut.campus.feature.procedures

import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.feature.procedures.preview.ProceduresPreviewFixtures
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class ProceduresScreenRoborazziTest {
    @Test
    fun awaitingBranch() = capture(ProceduresPreviewFixtures.awaitingQuestion())

    @Test
    fun regularReferral() = capture(ProceduresPreviewFixtures.inProgress())

    @Test
    fun emergency() = capture(ProceduresPreviewFixtures.emergencyBranch())

    @Test
    fun reviewDue() = capture(ProceduresPreviewFixtures.reviewDue())

    private fun capture(state: ProceduresUiState) {
        captureRoboImage {
            MaterialTheme {
                ProceduresScreen(state = state, onAction = {}, onBack = {})
            }
        }
    }
}
