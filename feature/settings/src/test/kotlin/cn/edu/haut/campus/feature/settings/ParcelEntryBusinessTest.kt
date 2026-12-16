package cn.edu.haut.campus.feature.settings

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.parcel.preview.ParcelHubPreviewFixtures
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiAction
import cn.edu.haut.campus.feature.settings.parcel.ui.ParcelHubScreenContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class ParcelEntryBusinessTest {
    @get:Rule val compose = createComposeRule()

    private data class Entry(val number: String, val source: String, val pickup: String?, val station: String?)
    private val saved = mutableListOf<Entry>()
    private val actions = object : ParcelHubUiAction by ParcelHubPreviewFixtures.previewNoOpActions {
        override suspend fun upsertParcelItemFromInput(
            trackingNumberRaw: String,
            carrierName: String,
            providerId: String,
            pickupCodeInput: String?,
            stationNameInput: String?,
            itemTitleInput: String?,
            rawNotificationText: String?
        ): Result<ParcelItemEntity> {
            saved.add(Entry(trackingNumberRaw, providerId, pickupCodeInput, stationNameInput))
            return Result.success(ParcelHubPreviewFixtures.sampleReadyParcel.copy(
                trackingNumber = trackingNumberRaw, pickupCode = pickupCodeInput, stationName = stationNameInput
            ))
        }
    }

    private fun open(parcels: List<ParcelItemEntity> = emptyList()) {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ParcelHubScreenContent(state = ParcelHubPreviewFixtures.content.copy(parcels = parcels), actions = actions, onBack = {})
            }
        }
    }

    private fun click(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

    @Test
    fun sourcesShowRealAvailabilityAndPastingRequiresConfirmation() {
        open()
        for (claim in listOf("自动同步全网快递", "登录小米账号", "同步快递", "同步全部快递")) {
            compose.onNodeWithText(claim).assertDoesNotExist()
        }
        compose.onNodeWithText("快递来源").performClick()
        compose.onNodeWithText("暂无可自动查询的快递平台").assertExists()
        compose.onNodeWithText("小米智能助理 · 研究中，未开放").assertExists()
        compose.onNodeWithText("快递100 · 已停用").assertExists()
        compose.onNodeWithText("登录小米账号").assertDoesNotExist()
        click("填写或粘贴取件通知")
        compose.onNodeWithTag("parcel-notice").performTextReplacement("【校园驿站】请凭取件码 A-1-2345 取件")
        compose.onNodeWithText("已识别取件码", substring = true).assertExists()
        compose.runOnIdle { assertTrue(saved.isEmpty()) }
        compose.onNodeWithText("保存快递").performClick()
        compose.runOnIdle {
            val entry = saved.single()
            assertTrue(ParcelHubEngine.isLocalNumber(entry.number))
            assertEquals("parcel.notification-parser", entry.source)
            assertEquals("A-1-2345", entry.pickup)
        }
    }

    @Test
    fun pickedUpHistoryDoesNotExposeTheRetainedCodeOrOfferUnverifiedTracking() {
        val picked = ParcelHubPreviewFixtures.sampleReadyParcel.copy(
            status = "PICKED_UP", sourcesJson = """["MANUAL"]""", estimatedDeliveryText = "已取件"
        )
        open(listOf(picked))
        compose.onNodeWithText("手动录入").assertExists()
        compose.onNodeWithText(requireNotNull(picked.pickupCode), substring = true).assertDoesNotExist()
        compose.onNodeWithText("刷新完整物流轨迹").assertDoesNotExist()
    }

    @Test
    fun newWaybillWithoutStationDoesNotClaimACampus() {
        open()
        click("添加快递")
        compose.onNodeWithTag("parcel-number").performTextReplacement("SF123456")
        compose.onNodeWithText("保存快递").performClick()
        compose.runOnIdle { assertEquals(ParcelHubEngine.UNKNOWN_STATION, saved.single().station) }
    }

    @Test
    fun clearingUnusableNoticeAllowsIndependentManualEntry() {
        open()
        click("添加快递")
        compose.onNodeWithTag("parcel-number").performTextReplacement("sf-123 456")
        compose.onNodeWithTag("parcel-notice").performTextReplacement("登录验证码，取件码 A-1-2345")
        compose.onNodeWithText("保存快递").assertIsNotEnabled()
        click("清空通知")
        compose.onNodeWithTag("parcel-pickup").performTextReplacement("B-2-3456")
        compose.onNodeWithTag("parcel-station").performTextReplacement("南门")
        compose.onNodeWithText("保存快递").performClick()
        compose.runOnIdle { assertEquals(listOf(Entry("SF123456", "parcel.manual", "B-2-3456", "南门")), saved) }
    }
}
