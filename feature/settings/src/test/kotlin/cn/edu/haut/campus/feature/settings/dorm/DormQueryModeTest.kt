package cn.edu.haut.campus.feature.settings.dorm

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.campusservices.OnlineUtilityRoomSnapshot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.dorm.preview.DormElectricityPreviewFixtures
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiAction
import cn.edu.haut.campus.feature.settings.dorm.ui.DormElectricityScreenContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-xhdpi")
class DormQueryModeTest {
    @get:Rule val ui = createComposeRule()

    @Test
    fun lookupTrackingAndUnbindingGoThroughSeparateActions() {
        val calls = mutableListOf<String>()
        val actions = object : DormElectricityUiAction by DormElectricityPreviewFixtures.previewActions {
            override suspend fun queryOnce(input: String?): Result<List<OnlineUtilityRoomSnapshot>> {
                calls += "单次"
                return Result.success(emptyList())
            }
            override suspend fun saveAndRefreshOnlineUtilities(
                rawAccount: String?, allowUnverified: Boolean
            ): Result<List<OnlineUtilityRoomSnapshot>> {
                calls += "开启"
                return Result.success(emptyList())
            }
            override suspend fun clearUtilityAccountAndOnlineCache() { calls += "撤回" }
        }
        ui.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DormElectricityScreenContent(DormElectricityPreviewFixtures.content, actions, {})
            }
        }
        ui.onNodeWithTag("utility-once").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(listOf("单次"), calls) }
        ui.onNodeWithTag("utility-track").performScrollTo().performClick()
        ui.onNodeWithText("停止采样并解绑").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(listOf("单次", "开启", "撤回"), calls) }
    }
}
