package cn.edu.haut.campus.feature.degree

import androidx.compose.runtime.Composable
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.degree.preview.DegreePreviewFixtures
import cn.edu.haut.campus.feature.degree.state.DegreeUiState
import cn.edu.haut.campus.feature.degree.ui.DegreeScreen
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
class DegreeScreenRoborazziTest {
    @Test fun loadingGolden() = capture(DegreePreviewFixtures.loading())
    @Test fun emptyGolden() = capture(DegreePreviewFixtures.empty())
    @Test fun readyDerivedGolden() = capture(DegreePreviewFixtures.readyDerived())
    @Test fun readyEstimatedGolden() = capture(DegreePreviewFixtures.readyEstimatedUnconfirmed())
    @Test fun readyUnclassifiedGolden() = capture(DegreePreviewFixtures.readyWithUnclassified())
    @Test fun importDialogGolden() = capture(DegreePreviewFixtures.importDialogOpen())
    @Test fun overrideDialogGolden() = capture(DegreePreviewFixtures.overrideDialogOpen())
    @Test fun errorGolden() = capture(DegreePreviewFixtures.error())

    private fun capture(state: DegreeUiState) = captureRoboImage { DegreeFixture(state) }
}

@Composable
private fun DegreeFixture(state: DegreeUiState) {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        DegreeScreen(state = state, onAction = {}, onBack = {})
    }
}
