package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.feature.settings.root.theme.freezeXiaxiaWithFeedback
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudioEdit
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudioEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class SettingsXiaxiaFeedbackTest {
    @get:Rule val compose = createComposeRule()

    @Test fun longPageShowsReceiptWithoutLosingPosition() = checkReceipt(1f, false)

    @Test
    @Config(qualifiers = "w320dp-h568dp-320dpi")
    fun smallScreenShowsReceiptAtDoubleTypeWithReducedMotion() = checkReceipt(2f, true)

    private fun checkReceipt(scale: Float, reduced: Boolean) {
        lateinit var scroll: ScrollState
        var offset = 0
        var feedback by mutableStateOf<String?>(null)
        var saved by mutableStateOf(XiaxiaMix())
        var writes = 0
        compose.setContent {
            CampusPreviewHarness(fontScale = scale, reduceMotion = reduced) {
                scroll = rememberScrollState()
                offset = with(LocalDensity.current) { 1200.dp.roundToPx() }
                SettingsRootScaffold(
                    showSystemSettingsMenu = true,
                    hasExternalBack = false,
                    activeSchoolName = "示例学校",
                    activeProfileLabel = "示例档案",
                    versionText = "测试版",
                    teachingWeek = null,
                    feedbackText = feedback,
                    scrollState = scroll,
                    onNavigateBack = {},
                    onOpenSystemSettings = {},
                    onNavigateToImporter = {},
                    onShowImportHistory = {},
                    onDismissFeedback = { feedback = null },
                    profileHomeContent = {},
                    systemSettingsContent = {
                        Spacer(Modifier.height(1200.dp))
                        XiaxiaStudioEntry(saved) {
                            freezeXiaxiaWithFeedback({ feedback }, { feedback = it }) {
                                XiaxiaStudioEdit(saved) { saved = it; writes++ }
                            }
                        }
                        Spacer(Modifier.height(1200.dp))
                    }
                )
            }
        }
        val open = compose.onNodeWithTag("xiaxia_open")
        open.assertIsNotDisplayed()
        compose.runOnIdle { runBlocking { scroll.scrollTo(offset) } }
        open.assertIsDisplayed().performClick()
        compose.onNodeWithTag("xiaxia_choices").performScrollToNode(hasTestTag("xiaxia_skin_INK"))
        compose.onNodeWithTag("xiaxia_skin_INK").performClick()
        compose.onNodeWithTag("xiaxia_apply").assertIsDisplayed().performClick()
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, writes)
            assertEquals(XiaxiaSkin.INK, saved.skin)
            assertEquals(offset, scroll.value)
        }

        val text = compose.onNodeWithText("已保存当前档案的界面与动效搭配")
        val ack = compose.onNodeWithTag("settings_root_feedback_dismiss")
        text.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        ack.assertIsDisplayed().assertHasClickAction().assertTextEquals("知道了")
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        val card = compose.onNodeWithTag("settings_root_feedback_card").getUnclippedBoundsInRoot()
        val screen = compose.onNodeWithTag("settings_root_container").getUnclippedBoundsInRoot()
        assertTrue(card.top >= screen.top && card.bottom <= screen.bottom)
        assertTrue(card.bottom <= open.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        ack.performTouchInput { click() }
        text.assertDoesNotExist()
        open.assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(offset, scroll.value)
            assertEquals(1, writes)
        }
    }
}
