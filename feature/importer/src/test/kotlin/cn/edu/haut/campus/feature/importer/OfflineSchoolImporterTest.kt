package cn.edu.haut.campus.feature.importer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.importer.ui.ImporterScreenContent
import cn.edu.haut.campus.feature.importer.ui.ImporterTab
import cn.edu.haut.campus.feature.importer.ui.ImporterUiActions
import cn.edu.haut.campus.feature.importer.ui.ImporterUiSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineSchoolImporterTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun staleWebSelectionCannotLoadAnotherSchoolAndLocalFilePickerRemainsAvailable() {
        val snapshot = ImporterUiSnapshot(
            termSubtitle = "第二校 · 合成未核验", selectedTab = ImporterTab.WEB_LOGIN,
            studentIdInput = "合成占位", hasSavedCredentials = true, offlineOnly = true
        )
        var picks = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ImporterScreenContent(
                    snapshot = snapshot,
                    actions = ImporterUiActions(onPickTimetableFile = { picks++ }),
                    webViewSlot = { error("离线身份不得加载教务网页登录") }
                )
            }
        }
        assertFalse(snapshot.canStartDirectSync)
        compose.onNodeWithTag("importer_offline_only").assertIsDisplayed()
        compose.onNodeWithTag("importer_tab_switcher").assertDoesNotExist()
        compose.onNodeWithText("账号登录").assertDoesNotExist()
        compose.onNodeWithText("网页登录").assertDoesNotExist()
        compose.onNodeWithTag("importer_input_csv_text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("importer_btn_pick_file").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, picks)
    }
}
