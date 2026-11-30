package cn.edu.haut.campus

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxUiState
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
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
class InboxScreenScreenshotTest {
    @Test
    fun editedReschedule() = capture(InboxPreviewFixtures.editedRescheduleState)

    @Test
    fun missingOriginalDate() = capture(InboxPreviewFixtures.missingDateState)

    @Test
    fun existingEventUpdate() = capture(InboxPreviewFixtures.revisedEventState)

    private fun capture(state: InboxUiState) {
        captureRoboImage {
            MaterialTheme {
                Surface {
                    InboxScreen(state = state, onAction = {})
                }
            }
        }
    }
}
