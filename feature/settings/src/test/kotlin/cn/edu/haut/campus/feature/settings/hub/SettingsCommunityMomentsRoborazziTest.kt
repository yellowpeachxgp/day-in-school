package cn.edu.haut.campus.feature.settings.hub

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.hub.preview.CampusCommunityPreviewFixtures
import cn.edu.haut.campus.feature.settings.hub.ui.CampusCommunityScreenContent
import cn.edu.haut.campus.feature.settings.hub.ui.CampusHospitalPharmacyDialog
import cn.edu.haut.campus.feature.settings.moments.preview.CampusMomentsPreviewFixtures
import cn.edu.haut.campus.feature.settings.moments.ui.CampusMomentsScreenContent
import cn.edu.haut.campus.feature.settings.moments.ui.MomentsPostDetailDialog
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02d 校园社区集市、校医院药价公示与互助广场 12 张黄金截图基线（4 场景 × 浅色 / 深色 / 200% 字号）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsCommunityMomentsRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun campusCommunity_light() {
        captureCommunityScreen(darkTheme = false, fontScale = 1f)
    }

    @Test
    fun campusCommunity_dark() {
        captureCommunityScreen(darkTheme = true, fontScale = 1f)
    }

    @Test
    fun campusCommunity_font200() {
        captureCommunityScreen(darkTheme = false, fontScale = 2.0f)
    }

    @Test
    fun hospitalPharmacyDialog_light() {
        captureHospitalPharmacyDialog(darkTheme = false, fontScale = 1f)
    }

    @Test
    fun hospitalPharmacyDialog_dark() {
        captureHospitalPharmacyDialog(darkTheme = true, fontScale = 1f)
    }

    @Test
    fun hospitalPharmacyDialog_font200() {
        captureHospitalPharmacyDialog(darkTheme = false, fontScale = 2.0f)
    }

    @Test
    fun campusMomentsList_light() {
        captureMomentsList(darkTheme = false, fontScale = 1f)
    }

    @Test
    fun campusMomentsList_dark() {
        captureMomentsList(darkTheme = true, fontScale = 1f)
    }

    @Test
    fun campusMomentsList_font200() {
        captureMomentsList(darkTheme = false, fontScale = 2.0f)
    }

    @Test
    fun campusMomentsDetail_light() {
        captureMomentsDetail(darkTheme = false, fontScale = 1f)
    }

    @Test
    fun campusMomentsDetail_dark() {
        captureMomentsDetail(darkTheme = true, fontScale = 1f)
    }

    @Test
    fun campusMomentsDetail_font200() {
        captureMomentsDetail(darkTheme = false, fontScale = 2.0f)
    }

    private fun captureCommunityScreen(darkTheme: Boolean, fontScale: Float) {
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                CampusCommunityScreenContent(
                    state = CampusCommunityPreviewFixtures.richContent,
                    actions = CampusCommunityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("社团与竞赛").assertExists()
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureHospitalPharmacyDialog(darkTheme: Boolean, fontScale: Float) {
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                CampusHospitalPharmacyDialog(
                    onDismiss = {},
                    onOpenUrl = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithText("校医院药品价格公示目录").assertExists()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    private fun captureMomentsList(darkTheme: Boolean, fontScale: Float) {
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                CampusMomentsScreenContent(
                    state = CampusMomentsPreviewFixtures.richContent,
                    actions = CampusMomentsPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("互助广场").assertExists()
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureMomentsDetail(darkTheme: Boolean, fontScale: Float) {
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                MomentsPostDetailDialog(
                    post = CampusMomentsPreviewFixtures.sampleDetailPost,
                    matchedClues = CampusMomentsPreviewFixtures.sampleDetailPost.matchedClues,
                    contactRequests = CampusMomentsPreviewFixtures.sampleContactRequests,
                    isMine = false,
                    viewerCloudUserId = "preview_viewer",
                    onDismiss = {},
                    onCopyContact = {},
                    onJumpToCluePost = {},
                    onToggleResolved = {},
                    onDelete = {}
                )
            }
        }
        composeRule.onNodeWithText(CampusMomentsPreviewFixtures.sampleDetailPost.title).assertExists()
        composeRule.onNode(isDialog()).captureRoboImage()
    }
}
