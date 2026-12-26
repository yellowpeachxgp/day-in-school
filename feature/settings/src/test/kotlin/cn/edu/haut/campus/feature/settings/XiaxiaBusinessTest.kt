package cn.edu.haut.campus.feature.settings

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSampleTheme
import cn.edu.haut.campus.core.model.*
import cn.edu.haut.campus.feature.settings.focus.preview.StudyFocusPreviewFixtures
import cn.edu.haut.campus.feature.settings.focus.state.StudyFocusUiAction
import cn.edu.haut.campus.feature.settings.focus.ui.StudyFocusScreenContent
import cn.edu.haut.campus.feature.settings.root.ui.StudioSample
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
class XiaxiaBusinessTest {
    @get:Rule val compose = createComposeRule()

    @Test fun focusEditsOnlyDraftAndStopsAtTheDomainLimits() {
        var state by mutableStateOf(StudyFocusPreviewFixtures.richContent)
        val actions = mutableListOf<StudyFocusUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.COUNT to "38-count-drag"))) {
                    StudyFocusScreenContent(state, {}) { action ->
                        actions.add(action)
                        if (action is StudyFocusUiAction.UpdateCustomMinutesInput) {
                            state = state.copy(customMinutesInput = action.value)
                        }
                    }
                }
            }
        }
        val handle = compose.onNodeWithTag("xiaxia_count")
        handle.performScrollTo().performTouchInput { swipe(center, percentOffset(.96f,.5f), 240) }
        compose.onNode(hasSetTextAction()).assertTextContains("26")
        compose.runOnIdle { state = state.copy(customMinutesInput = "180") }
        compose.onNodeWithTag("xiaxia_plus").assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(customMinutesInput = "1") }
        compose.onNodeWithTag("xiaxia_minus").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(listOf(StudyFocusUiAction.UpdateCustomMinutesInput("26")), actions)
            state = state.copy(customMinutesInput = "")
        }
        handle.assertDoesNotExist()
    }

    @Test fun realClocksFollowSessionAcrossMinuteBoundaryWithoutStartingAnotherSession() {
        val running = StudyFocusPreviewFixtures.richRunning
        var state by mutableStateOf(running)
        var id by mutableStateOf("31-clock-bounce")
        val actions = mutableListOf<StudyFocusUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.CLOCK to id))) {
                    StudyFocusScreenContent(state, {}) { actions.add(it) }
                }
            }
        }
        for (clock in XiaxiaCatalog.all.filter { it.issue == 31 }) {
            compose.runOnIdle { id = clock.id; state = running }
            compose.onNodeWithText("18:00").assertIsDisplayed()
            compose.runOnIdle { state = running.copy(nowMs = running.nowMs + 1000L) }
            compose.onNodeWithText("17:59").assertIsDisplayed()
            compose.mainClock.advanceTimeBy(1100)
            compose.onNodeWithText("17:59").assertIsDisplayed()
        }
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
    }

    @Test fun studioClockCanPauseAndReducedMotionRequiresAnExplicitStep() {
        var reduced by mutableStateOf(false)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = reduced) {
                StudioSample(XiaxiaMix(kit = MotionKit.MACHINE), MotionSlot.CLOCK)
            }
        }
        compose.mainClock.autoAdvance = false
        val play = compose.onNodeWithTag("xiaxia_clock_play")
        play.performClick()
        compose.mainClock.advanceTimeBy(1250)
        compose.onNodeWithText("24:59").assertExists()
        play.performClick()
        compose.mainClock.advanceTimeBy(2100)
        compose.onNodeWithText("24:59").assertExists()
        play.performClick()
        compose.mainClock.advanceTimeBy(250)
        compose.onNodeWithText("暂停").assertExists()
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { reduced = true }
        compose.waitForIdle()
        compose.onNodeWithText("时钟 · 机械腕表 · 已减少动态效果").assertExists()
        play.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithText("24:59").assertExists()
        compose.onNodeWithTag("xiaxia_clock_step").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithText("24:58").assertExists()
    }
}
