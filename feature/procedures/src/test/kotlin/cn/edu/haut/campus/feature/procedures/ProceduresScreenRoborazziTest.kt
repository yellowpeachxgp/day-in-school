package cn.edu.haut.campus.feature.procedures

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.procedures.preview.ProceduresPreviewFixtures
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h1060dp-xxhdpi")
class ProceduresScreenRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun awaitingBranch() = capture(ProceduresPreviewFixtures.awaitingQuestion())

    @Test
    fun regularReferral() = capture(ProceduresPreviewFixtures.inProgress())

    @Test
    fun emergency() = capture(ProceduresPreviewFixtures.emergencyBranch())

    @Test
    fun reviewDue() = capture(ProceduresPreviewFixtures.reviewDue())

    private fun capture(state: ProceduresUiState) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ProceduresScreen(state = state, onAction = {}, onBack = {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }
}
